package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.RouterLink;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.Datenfrist;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.AuswertungView;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.EditSprechtagView;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

@CssImport("./styles/components/sprechtag-table.css")
public class SprechtagTable extends Div {

  /**
   * Display order of the status actions offered in the row menu. Only what {@link
   * SprechtagStatus#selectableTransitions()} yields is offered — and even that only as a proposal:
   * whether the way can really be taken is decided by the aggregate at the click. The Abschluss
   * does not exist here; it is established by the daily job (#166).
   */
  private static final List<SprechtagStatus> TRANSITION_ORDER =
      List.of(
          SprechtagStatus.VEROEFFENTLICHT,
          SprechtagStatus.ENTWURF,
          SprechtagStatus.ABGESAGT);

  private final Div body = new Div();
  private final BiConsumer<SprechtagRow, SprechtagStatus> onStatusChange;
  private final Consumer<SprechtagRow> onDuplicate;
  private final Consumer<SprechtagRow> onShare;
  private final Consumer<SprechtagRow> onLoeschen;
  private final Function<SprechtagRow, List<String>> missingTermine;
  private final Consumer<SprechtagRow> onTermineErgaenzen;

  public SprechtagTable(
      List<SprechtagRow> sprechtage,
      BiConsumer<SprechtagRow, SprechtagStatus> onStatusChange,
      Consumer<SprechtagRow> onDuplicate,
      Consumer<SprechtagRow> onShare,
      Consumer<SprechtagRow> onLoeschen,
      Function<SprechtagRow, List<String>> missingTermine,
      Consumer<SprechtagRow> onTermineErgaenzen) {
    this.missingTermine = missingTermine;
    this.onTermineErgaenzen = onTermineErgaenzen;
    this.onStatusChange = onStatusChange;
    this.onDuplicate = onDuplicate;
    this.onShare = onShare;
    this.onLoeschen = onLoeschen;
    addClassName("sprechtag-table");
    body.addClassName("sprechtag-table__body");
    add(createHead(), body);
    setSprechtage(sprechtage);
  }

  public void setSprechtage(List<SprechtagRow> sprechtage) {
    body.removeAll();
    if (sprechtage.isEmpty()) {
      body.add(createEmptyState());
      return;
    }
    sprechtage.stream().map(this::createRow).forEach(body::add);
  }

  private Component createHead() {
    Div head = new Div();
    head.addClassName("sprechtag-table__head");
    head.add(
        headCell("manage-sprechtag.table.date"),
        headCell("manage-sprechtag.table.title"),
        headCell("manage-sprechtag.table.time"),
        headCell("manage-sprechtag.table.klassen"),
        headCell("manage-sprechtag.table.status"),
        new Span());
    return head;
  }

  private Component headCell(String translationKey) {
    Span cell = new Span(getTranslation(translationKey));
    cell.addClassName("sprechtag-table__head-cell");
    return cell;
  }

  private Component createEmptyState() {
    Div empty = new Div();
    empty.addClassName("sprechtag-table__empty");

    H3 title = new H3(getTranslation("manage-sprechtag.empty.title"));
    title.addClassName("sprechtag-table__empty-title");

    Div description = new Div();
    description.addClassName("sprechtag-table__empty-description");
    description.setText(getTranslation("manage-sprechtag.empty.description"));

    empty.add(title, description);
    return empty;
  }

  private Component createRow(SprechtagRow sprechtag) {
    Div row = new Div();
    row.addClassName("sprechtag-table__row");
    row.add(
        new DateBadge(sprechtag.date()),
        createTitle(sprechtag),
        createTime(sprechtag),
        createKlassen(sprechtag),
        new StatusBadge(sprechtag.status()),
        createMenu(sprechtag));
    return row;
  }

  private Component createTitle(SprechtagRow sprechtag) {
    Div title = new Div();
    title.addClassName("sprechtag-table__title-cell");

    Div name = new Div();
    name.addClassName("sprechtag-table__title");
    name.setText(sprechtag.title());
    title.add(name);

    if (sprechtag.location() != null && !sprechtag.location().isBlank()) {
      Div location = new Div();
      location.addClassName("sprechtag-table__location");
      location.add(VaadinIcon.MAP_MARKER.create(), new Span(sprechtag.location()));
      title.add(location);
    }

    if (sprechtag.datenfrist() != null) {
      title.add(createDatenfrist(sprechtag.datenfrist()));
    }

    if (sprechtag.notReached() > 0) {
      title.add(createNotReached(sprechtag));
    }

    return title;
  }

  /**
   * The notice on messages that have not reached their Familie (Issue #110) — calm like the
   * Datenfrist, but a link: the list for phoning through is in the Auswertung.
   */
  private Component createNotReached(SprechtagRow sprechtag) {
    String text =
        sprechtag.notReached() == 1
            ? getTranslation("manage-sprechtag.not-reached.one")
            : getTranslation("manage-sprechtag.not-reached.other", sprechtag.notReached());
    RouterLink link = new RouterLink(AuswertungView.class, sprechtag.id().toString());
    link.addClassName("sprechtag-table__not-reached");
    link.add(VaadinIcon.ENVELOPE_O.create(), new Span(text));
    return link;
  }

  /**
   * The advance warning before the Anonymisierung (Issue #128) — deliberately calm and without
   * escalation: it stands at every abgeschlossene row for a month.
   */
  private Component createDatenfrist(Datenfrist datenfrist) {
    Div notice = new Div();
    notice.addClassName("sprechtag-table__datenfrist");
    String date = Formats.dateLong(datenfrist.date());
    switch (datenfrist.type()) {
      case AVAILABLE_UNTIL ->
          notice.add(
              VaadinIcon.TIMER.create(),
              new Span(getTranslation("manage-sprechtag.datenfrist.available-until", date)));
      case REMOVED_ON -> {
        notice.addClassName("sprechtag-table__datenfrist--removed");
        notice.add(
            VaadinIcon.ERASER.create(),
            new Span(getTranslation("manage-sprechtag.datenfrist.removed-on", date)));
      }
    }
    return notice;
  }

  private Component createTime(SprechtagRow sprechtag) {
    Div time = new Div();
    time.addClassName("sprechtag-table__time");
    time.add(
        VaadinIcon.CLOCK.create(),
        new Span(Formats.time(sprechtag.start()) + "–" + Formats.time(sprechtag.end())));
    return time;
  }

  private Component createKlassen(SprechtagRow sprechtag) {
    Span klassen = new Span();
    klassen.addClassName("sprechtag-table__klassen");
    klassen.setText(String.join(", ", sprechtag.klassen()));
    return klassen;
  }

  private Component createMenu(SprechtagRow sprechtag) {
    Div menu = new Div();
    menu.addClassName("sprechtag-table__menu");
    menu.add(VaadinIcon.ELLIPSIS_DOTS_V.create());

    ContextMenu contextMenu = new ContextMenu(menu);
    contextMenu.setOpenOnClick(true);
    contextMenu.addItem(
        createMenuItemContent(VaadinIcon.EDIT, "manage-sprechtag.menu.edit"),
        event -> navigateToEdit(sprechtag));
    contextMenu.addItem(
        createMenuItemContent(VaadinIcon.COPY, "manage-sprechtag.menu.duplicate"),
        event -> onDuplicate.accept(sprechtag));
    if (sprechtag.status() == SprechtagStatus.VEROEFFENTLICHT
        || sprechtag.status() == SprechtagStatus.ABGESCHLOSSEN) {
      contextMenu.addItem(
          createMenuItemContent(VaadinIcon.CLIPBOARD_TEXT, "manage-sprechtag.menu.auswertung"),
          event -> navigateToAuswertung(sprechtag));
    }
    if (sprechtag.status() == SprechtagStatus.VEROEFFENTLICHT) {
      contextMenu.addItem(
          createMenuItemContent(VaadinIcon.LINK, "manage-sprechtag.menu.share"),
          event -> onShare.accept(sprechtag));
      // Only offered while someone is missing Termine — a proposal from a read model, decided again
      // by the use case at the click.
      if (!missingTermine.apply(sprechtag).isEmpty()) {
        contextMenu.addItem(
            createMenuItemContent(VaadinIcon.CALENDAR_CLOCK, "manage-sprechtag.menu.termine-ergaenzen"),
            event -> onTermineErgaenzen.accept(sprechtag));
      }
    }

    for (SprechtagStatus target : TRANSITION_ORDER) {
      if (sprechtag.status().selectableTransitions().contains(target)) {
        contextMenu.addItem(
            createMenuItemContent(iconFor(target), labelKeyFor(target)),
            event -> onStatusChange.accept(sprechtag, target));
      }
    }

    // Löschen cleans up mistakes and therefore stands only at the Entwurf (#132) — as a proposal
    // like the status changes above; the decision is made at the aggregate.
    if (sprechtag.status() == SprechtagStatus.ENTWURF) {
      contextMenu.addItem(
          createMenuItemContent(VaadinIcon.TRASH, "manage-sprechtag.menu.loeschen"),
          event -> onLoeschen.accept(sprechtag));
    }

    return menu;
  }

  private VaadinIcon iconFor(SprechtagStatus target) {
    return switch (target) {
      case VEROEFFENTLICHT -> VaadinIcon.PLAY;
      case ABGESAGT -> VaadinIcon.BAN;
      case ENTWURF -> VaadinIcon.PENCIL;
      case ABGESCHLOSSEN -> throw new IllegalArgumentException("No menu target: " + target);
    };
  }

  private String labelKeyFor(SprechtagStatus target) {
    return switch (target) {
      case VEROEFFENTLICHT -> "manage-sprechtag.menu.veroeffentlichen";
      case ABGESAGT -> "manage-sprechtag.menu.absagen";
      case ENTWURF -> "manage-sprechtag.menu.entwurf";
      case ABGESCHLOSSEN -> throw new IllegalArgumentException("No menu target: " + target);
    };
  }

  private Component createMenuItemContent(VaadinIcon icon, String translationKey) {
    Div content = new Div();
    content.addClassName("sprechtag-table__menu-item");
    content.add(icon.create(), new Span(getTranslation(translationKey)));
    return content;
  }

  private void navigateToEdit(SprechtagRow sprechtag) {
    getUI().ifPresent(ui -> ui.navigate(EditSprechtagView.ROUTE + "/" + sprechtag.id()));
  }

  private void navigateToAuswertung(SprechtagRow sprechtag) {
    getUI().ifPresent(ui -> ui.navigate(AuswertungView.ROUTE + "/" + sprechtag.id()));
  }
}
