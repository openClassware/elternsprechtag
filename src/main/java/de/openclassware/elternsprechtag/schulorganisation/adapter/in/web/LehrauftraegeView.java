package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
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
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StilllegenDialog;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrauftragItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The Lehraufträge page of the Stammdatenpflege: the Gesamtliste of all Lehraufträge with search,
 * filters for Klasse and Fach and "Auch stillgelegte zeigen" — the place for the
 * Schuljahreswechsel: select the old Lehraufträge, stilllegen them together. Built like
 * {@link KlassenView}.
 *
 * <p>The view is deliberately dumb: whether a Lehrauftrag may come back is decided by the use case
 * behind the presenter. What the view keeps is its own state — search text, filters, selection.
 */
@Route(value = LehrauftraegeView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class LehrauftraegeView extends Div {

  public static final String ROUTE = "stammdaten/lehrauftraege";

  private final LehrauftraegePresenter presenter;
  private final TextField search = new TextField();
  private final ComboBox<KlasseItem> klasse = new ComboBox<>();
  private final ComboBox<FachItem> fach = new ComboBox<>();
  private final Checkbox includeStillgelegt = new Checkbox();
  private final Checkbox selectAll = new Checkbox();
  private final Span selectionCount = new Span();
  private final Button stilllegenSelected = new Button();
  private final Button reaktivierenSelected = new Button();
  private final Div body = new Div();

  private final Set<UUID> selected = new HashSet<>();
  private List<LehrauftragItem> shown = List.of();

  LehrauftraegeView(LehrauftraegePresenter presenter) {
    this.presenter = presenter;
    addClassName("stammdaten-view");
    add(
        createBreadcrumb(),
        createHeader(),
        createSiblingLinks(),
        createFilterRow(),
        createSelectionRow(),
        createList());
    reload();
  }

  private Breadcrumb createBreadcrumb() {
    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("stammdaten-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), KlassenView.OVERVIEW_ROUTE);
    breadcrumb.addCurrent(getTranslation("stammdaten.lehrauftraege.breadcrumb"));
    return breadcrumb;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("stammdaten-view__header");
    header.add(new H2(getTranslation("stammdaten.lehrauftraege.title")));
    return header;
  }

  /** The way to the other Stammdaten pages — by path, each page is a route of its own. */
  private Div createSiblingLinks() {
    Div row =
        new Div(
            new Anchor(KlassenView.ROUTE, getTranslation("stammdaten.lehrauftraege.to-klassen")),
            new Anchor(FaecherView.ROUTE, getTranslation("stammdaten.lehrauftraege.to-faecher")));
    row.addClassName("stammdaten-view__siblings");
    return row;
  }

  private Div createFilterRow() {
    search.addClassName("stammdaten-view__search");
    search.setPlaceholder(getTranslation("stammdaten.lehrauftraege.search.placeholder"));
    search.setPrefixComponent(VaadinIcon.SEARCH.create());
    search.setClearButtonVisible(true);
    search.setValueChangeMode(ValueChangeMode.EAGER);
    search.addValueChangeListener(_ -> reload());

    klasse.addClassName("stammdaten-view__select");
    klasse.setPlaceholder(getTranslation("stammdaten.lehrauftraege.filter.klasse"));
    klasse.setItemLabelGenerator(KlasseItem::name);
    klasse.setItems(presenter.klassenForFilter());
    klasse.setClearButtonVisible(true);
    klasse.addValueChangeListener(_ -> reload());

    fach.addClassName("stammdaten-view__select");
    fach.setPlaceholder(getTranslation("stammdaten.lehrauftraege.filter.fach"));
    fach.setItemLabelGenerator(FachItem::name);
    fach.setItems(presenter.faecherForFilter());
    fach.setClearButtonVisible(true);
    fach.addValueChangeListener(_ -> reload());

    includeStillgelegt.setLabel(getTranslation("stammdaten.filter.include-stillgelegt"));
    includeStillgelegt.addClassName("stammdaten-view__include");
    includeStillgelegt.addValueChangeListener(_ -> reload());

    Div row = new Div(search, klasse, fach, includeStillgelegt);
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
              shown.stream().map(LehrauftragItem::id).forEach(selected::add);
            }
            renderList();
          }
        });

    selectionCount.addClassName("stammdaten-view__selection-count");

    stilllegenSelected.setIcon(VaadinIcon.ARCHIVE.create());
    stilllegenSelected.addThemeVariants(ButtonVariant.TERTIARY);
    stilllegenSelected.addClickListener(_ -> confirmStilllegen(selectedItems()));

    reaktivierenSelected.setIcon(VaadinIcon.ARROW_BACKWARD.create());
    reaktivierenSelected.addThemeVariants(ButtonVariant.TERTIARY);
    reaktivierenSelected.addClickListener(_ -> reaktivieren(selectedItems()));

    Div row = new Div(selectAll, selectionCount, stilllegenSelected, reaktivierenSelected);
    row.addClassName("stammdaten-view__selection-row");
    return row;
  }

  private Div createList() {
    Div head = new Div();
    head.addClassName("stammdaten-table__head");
    head.add(
        new Span(),
        headCell("stammdaten.lehrauftraege.column.klasse"),
        headCell("stammdaten.lehrauftraege.column.fach"),
        headCell("stammdaten.lehrauftraege.column.lehrkraft"),
        headCell("stammdaten.column.status"));
    Div table = new Div(head, body);
    table.addClassNames("stammdaten-table", "stammdaten-table--lehrauftraege");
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
    shown =
        presenter.list(
            search.getValue(),
            klasse.getValue() == null ? null : klasse.getValue().id(),
            fach.getValue() == null ? null : fach.getValue().id(),
            includeStillgelegt.getValue());
    Set<UUID> visible = new HashSet<>();
    shown.forEach(lehrauftrag -> visible.add(lehrauftrag.id()));
    selected.retainAll(visible);
    renderList();
  }

  private List<LehrauftragItem> selectedItems() {
    return shown.stream().filter(lehrauftrag -> selected.contains(lehrauftrag.id())).toList();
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
    H3 title = new H3(getTranslation("stammdaten.lehrauftraege.empty.title"));
    title.addClassName("stammdaten-table__empty-title");
    Div description = new Div();
    description.addClassName("stammdaten-table__empty-description");
    description.setText(getTranslation("stammdaten.lehrauftraege.empty.description"));
    empty.add(title, description);
    return empty;
  }

  private Component createRow(LehrauftragItem lehrauftrag) {
    Div row = new Div();
    row.addClassName("stammdaten-table__row");
    if (lehrauftrag.stillgelegt()) {
      row.addClassName("stammdaten-table__row--stillgelegt");
    }

    Checkbox mark = new Checkbox(selected.contains(lehrauftrag.id()));
    mark.addClassName("stammdaten-table__mark");
    mark.getElement()
        .setAttribute(
            "aria-label",
            getTranslation(
                "stammdaten.selection.row", lehrauftrag.klasse() + " " + lehrauftrag.fach()));
    mark.addValueChangeListener(
        event -> {
          if (event.getValue()) {
            selected.add(lehrauftrag.id());
          } else {
            selected.remove(lehrauftrag.id());
          }
          renderSelection();
        });

    Span klasseCell = new Span(lehrauftrag.klasse());
    klasseCell.addClassName("stammdaten-table__anchor");

    Span fachCell = new Span(lehrauftrag.fach());
    fachCell.addClassNames("stammdaten-table__cell", "stammdaten-table__cell--fach");

    Span lehrkraft =
        new Span(
            getTranslation(
                "stammdaten.lehrauftraege.lehrkraft",
                lehrauftrag.firstName(),
                lehrauftrag.lastName(),
                lehrauftrag.kuerzel()));
    lehrkraft.addClassNames("stammdaten-table__cell", "stammdaten-table__cell--lehrkraft");

    row.add(mark, klasseCell, fachCell, lehrkraft, createStatus(lehrauftrag));
    return row;
  }

  /** Active, hidden (with the reason) or stillgelegt — a hidden one is active, only not offered. */
  private Div createStatus(LehrauftragItem lehrauftrag) {
    Div status = new Div(new StillgelegtBadge(lehrauftrag.stillgelegt()));
    status.addClassName("stammdaten-table__status");
    if (lehrauftrag.verdeckt()) {
      String reasons =
          lehrauftrag.verdeckungen().stream()
              .map(reason -> getTranslation("stammdaten.lehrauftraege.verdeckt." + reason.name()))
              .collect(Collectors.joining(", "));
      Span hidden = new Span(getTranslation("stammdaten.lehrauftraege.verdeckt", reasons));
      hidden.addClassName("stammdaten-table__hidden");
      status.add(hidden);
    }
    return status;
  }

  /** Only the counters follow a mark — rebuilding the rows would steal the focus. */
  private void renderSelection() {
    selectAll.setValue(!shown.isEmpty() && selected.size() == shown.size());
    selectionCount.setText(getTranslation("stammdaten.selection.count", selected.size()));
    long toStilllegen = selectedItems().stream().filter(item -> !item.stillgelegt()).count();
    long toReaktivieren = selectedItems().stream().filter(LehrauftragItem::stillgelegt).count();
    stilllegenSelected.setText(getTranslation("stammdaten.selection.stilllegen", toStilllegen));
    stilllegenSelected.setEnabled(toStilllegen > 0);
    reaktivierenSelected.setText(
        getTranslation("stammdaten.selection.reaktivieren", toReaktivieren));
    reaktivierenSelected.setEnabled(toReaktivieren > 0);
  }

  // --- Actions ---------------------------------------------------------------------------------

  private void confirmStilllegen(List<LehrauftragItem> lehrauftraege) {
    List<LehrauftragItem> active = lehrauftraege.stream().filter(item -> !item.stillgelegt()).toList();
    if (active.isEmpty()) {
      return;
    }
    new StilllegenDialog(
            getTranslation("stammdaten.lehrauftraege.stilllegen.title"),
            getTranslation("stammdaten.lehrauftraege.stilllegen.question", active.size()),
            getTranslation("stammdaten.lehrauftraege.stilllegen.confirm", active.size()),
            () -> {
              StammdatenMessages.show(
                  this, presenter.stilllegen(active.stream().map(LehrauftragItem::id).toList()));
              selected.clear();
              reload();
            })
        .open();
  }

  private void reaktivieren(List<LehrauftragItem> lehrauftraege) {
    List<UUID> stillgelegt =
        lehrauftraege.stream().filter(LehrauftragItem::stillgelegt).map(LehrauftragItem::id).toList();
    if (stillgelegt.isEmpty()) {
      return;
    }
    presenter.reaktivieren(stillgelegt).forEach(message -> StammdatenMessages.show(this, message));
    selected.clear();
    reload();
  }
}
