package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.layout.Breadcrumb;
import de.openclassware.elternsprechtag.layout.MainLayout;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.NameDialog;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StilllegenDialog;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The first page of the Stammdatenpflege: Klassen. List with search and the filter "Auch
 * stillgelegte zeigen", create and rename in a dialog, Stilllegen one by one or by selection,
 * Reaktivieren.
 *
 * <p>The view is deliberately dumb: what is allowed is decided by the use cases behind the
 * presenter. What the view keeps is its own state — search text, filter, selection.
 */
@Route(value = KlassenView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class KlassenView extends Div {

  public static final String ROUTE = "stammdaten/klassen";

  /** The route of the Organizer overview — by path, as this context does not know the Sprechtag. */
  public static final String OVERVIEW_ROUTE = "organizers";

  private final KlassenPresenter presenter;
  private final TextField search = new TextField();
  private final Checkbox includeStillgelegt = new Checkbox();
  private final Checkbox selectAll = new Checkbox();
  private final Span selectionCount = new Span();
  private final Button stilllegenSelected = new Button();
  private final Div body = new Div();

  private final Set<UUID> selected = new HashSet<>();
  private List<KlasseItem> shown = List.of();

  KlassenView(KlassenPresenter presenter) {
    this.presenter = presenter;
    addClassName("stammdaten-view");
    add(
        createBreadcrumb(),
        createHeader(),
        createSiblingLink(),
        createFilterRow(),
        createSelectionRow(),
        createList());
    reload();
  }

  private Breadcrumb createBreadcrumb() {
    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("stammdaten-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), OVERVIEW_ROUTE);
    breadcrumb.addCurrent(getTranslation("stammdaten.klassen.breadcrumb"));
    return breadcrumb;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("stammdaten-view__header");
    Button create = new Button(getTranslation("stammdaten.klassen.create"));
    create.addClassName("stammdaten-view__create-button");
    create.setIcon(VaadinIcon.PLUS.create());
    create.addThemeVariants(ButtonVariant.PRIMARY);
    create.addClickListener(_ -> openCreateDialog());
    header.add(new H2(getTranslation("stammdaten.klassen.title")), create);
    return header;
  }

  /** The way to the other Stammdaten pages - by path, each page is a route of its own. */
  private Div createSiblingLink() {
    Div row =
        new Div(
            new Anchor(FaecherView.ROUTE, getTranslation("stammdaten.klassen.to-faecher")),
            new Anchor(
                LehrkraefteView.ROUTE, getTranslation("stammdaten.klassen.to-lehrkraefte")),
            new Anchor(
                LehrauftraegeView.ROUTE, getTranslation("stammdaten.klassen.to-lehrauftraege")));
    row.addClassName("stammdaten-view__siblings");
    return row;
  }

  private Div createFilterRow() {
    search.addClassName("stammdaten-view__search");
    search.setPlaceholder(getTranslation("stammdaten.search.placeholder"));
    search.setPrefixComponent(VaadinIcon.SEARCH.create());
    search.setClearButtonVisible(true);
    search.setValueChangeMode(ValueChangeMode.EAGER);
    search.addValueChangeListener(_ -> reload());

    includeStillgelegt.setLabel(getTranslation("stammdaten.filter.include-stillgelegt"));
    includeStillgelegt.addClassName("stammdaten-view__include");
    includeStillgelegt.addValueChangeListener(_ -> reload());

    Div row = new Div(search, includeStillgelegt);
    row.addClassName("stammdaten-view__filter-row");
    return row;
  }

  private Div createSelectionRow() {
    selectAll.setLabel(getTranslation("stammdaten.selection.all"));
    selectAll.addValueChangeListener(
        event -> {
          if (event.isFromClient()) {
            selected.clear();
            if (event.getValue()) {
              shown.stream().map(KlasseItem::id).forEach(selected::add);
            }
            renderList();
          }
        });

    selectionCount.addClassName("stammdaten-view__selection-count");

    stilllegenSelected.setIcon(VaadinIcon.ARCHIVE.create());
    stilllegenSelected.addThemeVariants(ButtonVariant.TERTIARY);
    stilllegenSelected.addClickListener(_ -> confirmStilllegen(selectedItems()));

    Div row = new Div(selectAll, selectionCount, stilllegenSelected);
    row.addClassName("stammdaten-view__selection-row");
    return row;
  }

  private Div createList() {
    Div head = new Div();
    head.addClassName("stammdaten-table__head");
    head.add(
        new Span(),
        headCell("stammdaten.klassen.column.name"),
        headCell("stammdaten.column.status"),
        new Span());
    Div table = new Div(head, body);
    table.addClassName("stammdaten-table");
    body.addClassName("stammdaten-table__body");
    return table;
  }

  private Span headCell(String key) {
    Span cell = new Span(getTranslation(key));
    cell.addClassName("stammdaten-table__head-cell");
    return cell;
  }

  // --- State -----------------------------------------------------------------------------------

  private void reload() {
    shown = presenter.list(search.getValue(), includeStillgelegt.getValue());
    Set<UUID> visible = new HashSet<>();
    shown.forEach(klasse -> visible.add(klasse.id()));
    selected.retainAll(visible);
    renderList();
  }

  private List<KlasseItem> selectedItems() {
    return shown.stream().filter(klasse -> selected.contains(klasse.id())).toList();
  }

  private void renderList() {
    body.removeAll();
    if (shown.isEmpty()) {
      body.add(createEmptyState());
    }
    shown.stream().map(this::createRow).forEach(body::add);
    renderSelection();
  }

  private Component createEmptyState() {
    Div empty = new Div();
    empty.addClassName("stammdaten-table__empty");
    H3 title = new H3(getTranslation("stammdaten.klassen.empty.title"));
    title.addClassName("stammdaten-table__empty-title");
    Div description = new Div();
    description.addClassName("stammdaten-table__empty-description");
    description.setText(getTranslation("stammdaten.klassen.empty.description"));
    empty.add(title, description);
    return empty;
  }

  private Component createRow(KlasseItem klasse) {
    Div row = new Div();
    row.addClassName("stammdaten-table__row");
    if (klasse.stillgelegt()) {
      row.addClassName("stammdaten-table__row--stillgelegt");
    }

    Checkbox mark = new Checkbox(selected.contains(klasse.id()));
    mark.addClassName("stammdaten-table__mark");
    mark.getElement().setAttribute("aria-label", getTranslation("stammdaten.selection.row", klasse.name()));
    mark.addValueChangeListener(
        event -> {
          if (event.getValue()) {
            selected.add(klasse.id());
          } else {
            selected.remove(klasse.id());
          }
          renderSelection();
        });

    Span name = new Span(klasse.name());
    name.addClassName("stammdaten-table__anchor");

    Div status = new Div(new StillgelegtBadge(klasse.stillgelegt()));
    status.addClassName("stammdaten-table__status");

    row.add(mark, name, status, createActions(klasse));
    return row;
  }

  /** Only the counters follow a mark — rebuilding the rows would steal the focus. */
  private void renderSelection() {
    selectAll.setValue(!shown.isEmpty() && selected.size() == shown.size());
    selectionCount.setText(getTranslation("stammdaten.selection.count", selected.size()));
    stilllegenSelected.setText(getTranslation("stammdaten.selection.stilllegen", selected.size()));
    stilllegenSelected.setEnabled(
        selectedItems().stream().anyMatch(klasse -> !klasse.stillgelegt()));
  }

  private Div createActions(KlasseItem klasse) {
    Div actions = new Div();
    actions.addClassName("stammdaten-table__actions");

    if (klasse.stillgelegt()) {
      Button reaktivieren = actionButton(VaadinIcon.ARROW_BACKWARD, "stammdaten.action.reaktivieren");
      reaktivieren.addClickListener(_ -> reaktivieren(klasse));
      actions.add(reaktivieren);
    } else {
      Button rename = actionButton(VaadinIcon.EDIT, "stammdaten.action.rename");
      rename.addClickListener(_ -> openRenameDialog(klasse));
      Button stilllegen = actionButton(VaadinIcon.ARCHIVE, "stammdaten.action.stilllegen");
      stilllegen.addClickListener(_ -> confirmStilllegen(List.of(klasse)));
      actions.add(rename, stilllegen);
    }
    return actions;
  }

  private Button actionButton(VaadinIcon icon, String labelKey) {
    Button button = new Button(getTranslation(labelKey), icon.create());
    button.addThemeVariants(ButtonVariant.TERTIARY);
    button.addClassName("stammdaten-table__action");
    return button;
  }

  // --- Actions ---------------------------------------------------------------------------------

  private void openCreateDialog() {
    new NameDialog(
            getTranslation("stammdaten.klassen.create"),
            getTranslation("stammdaten.klassen.field.name"),
            "",
            getTranslation("stammdaten.klassen.create.confirm"),
            name -> refusalOrReload(presenter.create(name)))
        .open();
  }

  private void openRenameDialog(KlasseItem klasse) {
    new NameDialog(
            getTranslation("stammdaten.klassen.rename.title", klasse.name()),
            getTranslation("stammdaten.klassen.field.name"),
            klasse.name(),
            getTranslation("stammdaten.klassen.rename.confirm"),
            name -> refusalOrReload(presenter.rename(klasse.id(), name)))
        .open();
  }

  private void confirmStilllegen(List<KlasseItem> klassen) {
    List<KlasseItem> active = klassen.stream().filter(klasse -> !klasse.stillgelegt()).toList();
    if (active.isEmpty()) {
      return;
    }
    String question =
        active.size() == 1
            ? getTranslation("stammdaten.klassen.stilllegen.question.one", active.get(0).name())
            : getTranslation("stammdaten.klassen.stilllegen.question.other", active.size());
    new StilllegenDialog(
            getTranslation("stammdaten.klassen.stilllegen.title"),
            question,
            getTranslation("stammdaten.klassen.stilllegen.confirm", active.size()),
            () -> {
              StammdatenMessages.show(
                  this, presenter.stilllegen(active.stream().map(KlasseItem::id).toList()));
              selected.clear();
              reload();
            })
        .open();
  }

  private void reaktivieren(KlasseItem klasse) {
    StammdatenMessages.show(this, presenter.reaktivieren(klasse.id(), klasse.name()));
    reload();
  }

  /**
   * For the dialogs: a refusal goes back to the dialog as text and is shown at the field, a success
   * is reported and the list reloaded.
   */
  private String refusalOrReload(Message message) {
    if (message.error()) {
      return message.text(this);
    }
    StammdatenMessages.show(this, message);
    reload();
    return null;
  }
}
