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
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.FachDialog;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.FachDialog.Refusal;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StilllegenDialog;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Fächer page of the Stammdatenpflege: list with search and the filter "Auch stillgelegte
 * zeigen", create and change (name, Kürzel) in a dialog, Stilllegen one by one or by selection,
 * Reaktivieren. Built like {@link KlassenView}.
 *
 * <p>The view is deliberately dumb: what is allowed is decided by the use cases behind the
 * presenter. What the view keeps is its own state — search text, filter, selection.
 */
@Route(value = FaecherView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class FaecherView extends Div {

  public static final String ROUTE = "stammdaten/faecher";

  private final FaecherPresenter presenter;
  private final TextField search = new TextField();
  private final Checkbox includeStillgelegt = new Checkbox();
  private final Checkbox selectAll = new Checkbox();
  private final Span selectionCount = new Span();
  private final Button stilllegenSelected = new Button();
  private final Div body = new Div();

  private final Set<UUID> selected = new HashSet<>();
  private List<FachItem> shown = List.of();

  FaecherView(FaecherPresenter presenter) {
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
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), KlassenView.OVERVIEW_ROUTE);
    breadcrumb.addCurrent(getTranslation("stammdaten.faecher.breadcrumb"));
    return breadcrumb;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("stammdaten-view__header");
    Button create = new Button(getTranslation("stammdaten.faecher.create"));
    create.addClassName("stammdaten-view__create-button");
    create.setIcon(VaadinIcon.PLUS.create());
    create.addThemeVariants(ButtonVariant.PRIMARY);
    create.addClickListener(_ -> openCreateDialog());
    header.add(new H2(getTranslation("stammdaten.faecher.title")), create);
    return header;
  }

  /** The way to the other Stammdaten pages — by path, each page is a route of its own. */
  private Div createSiblingLink() {
    Div row =
        new Div(
            new Anchor(KlassenView.ROUTE, getTranslation("stammdaten.faecher.to-klassen")),
            new Anchor(
                LehrkraefteView.ROUTE, getTranslation("stammdaten.faecher.to-lehrkraefte")),
            new Anchor(
                LehrauftraegeView.ROUTE, getTranslation("stammdaten.faecher.to-lehrauftraege")));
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
              shown.stream().map(FachItem::id).forEach(selected::add);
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
        headCell("stammdaten.faecher.column.name"),
        headCell("stammdaten.faecher.column.kuerzel"),
        headCell("stammdaten.column.status"),
        new Span());
    Div table = new Div(head, body);
    table.addClassNames("stammdaten-table", "stammdaten-table--faecher");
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
    shown.forEach(fach -> visible.add(fach.id()));
    selected.retainAll(visible);
    renderList();
  }

  private List<FachItem> selectedItems() {
    return shown.stream().filter(fach -> selected.contains(fach.id())).toList();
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
    H3 title = new H3(getTranslation("stammdaten.faecher.empty.title"));
    title.addClassName("stammdaten-table__empty-title");
    Div description = new Div();
    description.addClassName("stammdaten-table__empty-description");
    description.setText(getTranslation("stammdaten.faecher.empty.description"));
    empty.add(title, description);
    return empty;
  }

  private Component createRow(FachItem fach) {
    Div row = new Div();
    row.addClassName("stammdaten-table__row");
    if (fach.stillgelegt()) {
      row.addClassName("stammdaten-table__row--stillgelegt");
    }

    Checkbox mark = new Checkbox(selected.contains(fach.id()));
    mark.addClassName("stammdaten-table__mark");
    mark.getElement()
        .setAttribute("aria-label", getTranslation("stammdaten.selection.row", fach.name()));
    mark.addValueChangeListener(
        event -> {
          if (event.getValue()) {
            selected.add(fach.id());
          } else {
            selected.remove(fach.id());
          }
          renderSelection();
        });

    Span name = new Span(fach.name());
    name.addClassName("stammdaten-table__anchor");

    Span kuerzel = new Span(fach.kuerzel());
    kuerzel.addClassName("stammdaten-table__kuerzel");

    Div status = new Div(new StillgelegtBadge(fach.stillgelegt()));
    status.addClassName("stammdaten-table__status");

    row.add(mark, name, kuerzel, status, createActions(fach));
    return row;
  }

  /** Only the counters follow a mark — rebuilding the rows would steal the focus. */
  private void renderSelection() {
    selectAll.setValue(!shown.isEmpty() && selected.size() == shown.size());
    selectionCount.setText(getTranslation("stammdaten.selection.count", selected.size()));
    stilllegenSelected.setText(getTranslation("stammdaten.selection.stilllegen", selected.size()));
    stilllegenSelected.setEnabled(selectedItems().stream().anyMatch(fach -> !fach.stillgelegt()));
  }

  private Div createActions(FachItem fach) {
    Div actions = new Div();
    actions.addClassName("stammdaten-table__actions");

    if (fach.stillgelegt()) {
      Button reaktivieren =
          actionButton(VaadinIcon.ARROW_BACKWARD, "stammdaten.action.reaktivieren");
      reaktivieren.addClickListener(_ -> reaktivieren(fach));
      actions.add(reaktivieren);
    } else {
      Button change = actionButton(VaadinIcon.EDIT, "stammdaten.action.change");
      change.addClickListener(_ -> openChangeDialog(fach));
      Button stilllegen = actionButton(VaadinIcon.ARCHIVE, "stammdaten.action.stilllegen");
      stilllegen.addClickListener(_ -> confirmStilllegen(List.of(fach)));
      actions.add(change, stilllegen);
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
    new FachDialog(
            getTranslation("stammdaten.faecher.create"),
            getTranslation("stammdaten.faecher.field.name"),
            getTranslation("stammdaten.faecher.field.kuerzel"),
            "",
            "",
            getTranslation("stammdaten.faecher.create.confirm"),
            (name, kuerzel) -> refusalOrReload(presenter.create(name, kuerzel)))
        .open();
  }

  private void openChangeDialog(FachItem fach) {
    new FachDialog(
            getTranslation("stammdaten.faecher.change.title", fach.name()),
            getTranslation("stammdaten.faecher.field.name"),
            getTranslation("stammdaten.faecher.field.kuerzel"),
            fach.name(),
            fach.kuerzel(),
            getTranslation("stammdaten.faecher.change.confirm"),
            (name, kuerzel) -> refusalOrReload(presenter.change(fach.id(), name, kuerzel)))
        .open();
  }

  private void confirmStilllegen(List<FachItem> faecher) {
    List<FachItem> active = faecher.stream().filter(fach -> !fach.stillgelegt()).toList();
    if (active.isEmpty()) {
      return;
    }
    String question =
        active.size() == 1
            ? getTranslation("stammdaten.faecher.stilllegen.question.one", active.get(0).name())
            : getTranslation("stammdaten.faecher.stilllegen.question.other", active.size());
    new StilllegenDialog(
            getTranslation("stammdaten.faecher.stilllegen.title"),
            question,
            getTranslation("stammdaten.faecher.stilllegen.confirm", active.size()),
            () -> {
              StammdatenMessages.show(
                  this, presenter.stilllegen(active.stream().map(FachItem::id).toList()));
              selected.clear();
              reload();
            })
        .open();
  }

  private void reaktivieren(FachItem fach) {
    StammdatenMessages.show(this, presenter.reaktivieren(fach));
    reload();
  }

  /**
   * For the dialogs: a refusal goes back to the dialog and is shown at the field, a success is
   * reported and the list reloaded.
   */
  private Refusal refusalOrReload(Message message) {
    if (message.error()) {
      return new Refusal(message.text(this), message.key().endsWith("kuerzel"));
    }
    StammdatenMessages.show(this, message);
    reload();
    return null;
  }
}
