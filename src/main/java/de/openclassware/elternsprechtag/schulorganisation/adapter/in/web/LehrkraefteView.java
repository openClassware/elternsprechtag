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

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Refusal;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StilllegenDialog;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Lehrkräfte page of the Stammdatenpflege: list with search and the filter "Auch stillgelegte
 * zeigen", create and change (name, Kürzel) in a dialog, Stilllegen one by one or by selection,
 * Reaktivieren. Built like {@link KlassenView}.
 *
 * <p>The view is deliberately dumb: what is allowed is decided by the use cases behind the
 * presenter. What the view keeps is its own state — search text, filter, selection.
 */
@Route(value = LehrkraefteView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class LehrkraefteView extends Div {

  public static final String ROUTE = "stammdaten/lehrkraefte";

  private final LehrkraeftePresenter presenter;
  private final TextField search = new TextField();
  private final Checkbox includeStillgelegt = new Checkbox();
  private final Checkbox selectAll = new Checkbox();
  private final Span selectionCount = new Span();
  private final Button stilllegenSelected = new Button();
  private final Div body = new Div();

  private final Set<UUID> selected = new HashSet<>();
  private List<LehrkraftItem> shown = List.of();

  LehrkraefteView(LehrkraeftePresenter presenter) {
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
    breadcrumb.addCurrent(getTranslation("stammdaten.lehrkraefte.breadcrumb"));
    return breadcrumb;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("stammdaten-view__header");
    Button create = new Button(getTranslation("stammdaten.lehrkraefte.create"));
    create.addClassName("stammdaten-view__create-button");
    create.setIcon(VaadinIcon.PLUS.create());
    create.addThemeVariants(ButtonVariant.PRIMARY);
    create.addClickListener(_ -> openCreateDialog());
    header.add(new H2(getTranslation("stammdaten.lehrkraefte.title")), create);
    return header;
  }

  /** The way to the other Stammdaten pages — by path, each page is a route of its own. */
  private Div createSiblingLink() {
    Div row =
        new Div(
            new Anchor(KlassenView.ROUTE, getTranslation("stammdaten.lehrkraefte.to-klassen")),
            new Anchor(FaecherView.ROUTE, getTranslation("stammdaten.lehrkraefte.to-faecher")),
            new Anchor(
                LehrauftraegeView.ROUTE, getTranslation("stammdaten.lehrkraefte.to-lehrauftraege")));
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
              shown.stream().map(LehrkraftItem::id).forEach(selected::add);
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
        headCell("stammdaten.lehrkraefte.column.name"),
        headCell("stammdaten.lehrkraefte.column.kuerzel"),
        headCell("stammdaten.column.status"),
        new Span());
    Div table = new Div(head, body);
    table.addClassNames("stammdaten-table", "stammdaten-table--lehrkraefte");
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
    shown.forEach(lehrkraft -> visible.add(lehrkraft.id()));
    selected.retainAll(visible);
    renderList();
  }

  private List<LehrkraftItem> selectedItems() {
    return shown.stream().filter(lehrkraft -> selected.contains(lehrkraft.id())).toList();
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
    H3 title = new H3(getTranslation("stammdaten.lehrkraefte.empty.title"));
    title.addClassName("stammdaten-table__empty-title");
    Div description = new Div();
    description.addClassName("stammdaten-table__empty-description");
    description.setText(getTranslation("stammdaten.lehrkraefte.empty.description"));
    empty.add(title, description);
    return empty;
  }

  private Component createRow(LehrkraftItem lehrkraft) {
    Div row = new Div();
    row.addClassName("stammdaten-table__row");
    if (lehrkraft.stillgelegt()) {
      row.addClassName("stammdaten-table__row--stillgelegt");
    }

    Checkbox mark = new Checkbox(selected.contains(lehrkraft.id()));
    mark.addClassName("stammdaten-table__mark");
    mark.getElement()
        .setAttribute("aria-label", getTranslation("stammdaten.selection.row", LehrkraeftePresenter.displayName(lehrkraft)));
    mark.addValueChangeListener(
        event -> {
          if (event.getValue()) {
            selected.add(lehrkraft.id());
          } else {
            selected.remove(lehrkraft.id());
          }
          renderSelection();
        });

    Anchor name =
        new Anchor(
            LehrkraftView.ROUTE + "/" + lehrkraft.id(),
            LehrkraeftePresenter.displayName(lehrkraft));
    name.addClassName("stammdaten-table__anchor");

    Span kuerzel = new Span(lehrkraft.kuerzel());
    kuerzel.addClassName("stammdaten-table__kuerzel");

    Div status = new Div(new StillgelegtBadge(lehrkraft.stillgelegt()));
    status.addClassName("stammdaten-table__status");

    row.add(mark, name, kuerzel, status, createActions(lehrkraft));
    return row;
  }

  /** Only the counters follow a mark — rebuilding the rows would steal the focus. */
  private void renderSelection() {
    selectAll.setValue(!shown.isEmpty() && selected.size() == shown.size());
    selectionCount.setText(getTranslation("stammdaten.selection.count", selected.size()));
    stilllegenSelected.setText(getTranslation("stammdaten.selection.stilllegen", selected.size()));
    stilllegenSelected.setEnabled(selectedItems().stream().anyMatch(lehrkraft -> !lehrkraft.stillgelegt()));
  }

  private Div createActions(LehrkraftItem lehrkraft) {
    Div actions = new Div();
    actions.addClassName("stammdaten-table__actions");

    if (lehrkraft.stillgelegt()) {
      Button reaktivieren =
          actionButton(VaadinIcon.ARROW_BACKWARD, "stammdaten.action.reaktivieren");
      reaktivieren.addClickListener(_ -> reaktivieren(lehrkraft));
      actions.add(reaktivieren);
    } else {
      Button change = actionButton(VaadinIcon.EDIT, "stammdaten.action.change");
      change.addClickListener(_ -> openChangeDialog(lehrkraft));
      Button stilllegen = actionButton(VaadinIcon.ARCHIVE, "stammdaten.action.stilllegen");
      stilllegen.addClickListener(_ -> confirmStilllegen(List.of(lehrkraft)));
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
    LehrkraftDialogs.create(
            this,
            input ->
                refusalOrReload(
                    presenter.create(input.firstName(), input.lastName(), input.kuerzel())))
        .open();
  }

  private void openChangeDialog(LehrkraftItem lehrkraft) {
    LehrkraftDialogs.change(
            this,
            lehrkraft,
            input ->
                refusalOrReload(
                    presenter.change(
                        lehrkraft.id(), input.firstName(), input.lastName(), input.kuerzel())))
        .open();
  }

  private void confirmStilllegen(List<LehrkraftItem> lehrkraefte) {
    List<LehrkraftItem> active = lehrkraefte.stream().filter(lehrkraft -> !lehrkraft.stillgelegt()).toList();
    if (active.isEmpty()) {
      return;
    }
    String question =
        active.size() == 1
            ? getTranslation("stammdaten.lehrkraefte.stilllegen.question.one", LehrkraeftePresenter.displayName(active.get(0)))
            : getTranslation("stammdaten.lehrkraefte.stilllegen.question.other", active.size());
    new StilllegenDialog(
            getTranslation("stammdaten.lehrkraefte.stilllegen.title"),
            question,
            getTranslation("stammdaten.lehrkraefte.stilllegen.confirm", active.size()),
            () -> {
              StammdatenMessages.show(
                  this, presenter.stilllegen(active.stream().map(LehrkraftItem::id).toList()));
              selected.clear();
              reload();
            })
        .open();
  }

  private void reaktivieren(LehrkraftItem lehrkraft) {
    StammdatenMessages.show(this, presenter.reaktivieren(lehrkraft));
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
