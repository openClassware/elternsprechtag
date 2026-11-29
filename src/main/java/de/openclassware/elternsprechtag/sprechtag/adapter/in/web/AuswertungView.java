package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AttachmentType;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.NotReached;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.Offer;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.AuswertungPresenter.AusfallOutcome;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.AuswertungPresenter.PlanDisplay;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.SprechtagMessages.Message;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.AngabenEntfernenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.AusfallDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.Breadcrumb;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.BuchungStornierenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.UmbuchenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import jakarta.annotation.security.RolesAllowed;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Organizer Auswertung of a Sprechtag: schedule per Lehrkraft. Deliberately dumb — loading and
 * filter decisions lie in the {@link AuswertungPresenter}; the view only holds the current filter
 * selection and the search term (per-view state) and renders the delivered read model.
 */
@Route(value = AuswertungView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/auswertung-view.css")
public class AuswertungView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = "auswertung";

  private final AuswertungPresenter presenter;

  private final H2 headerTitle = new H2();
  private final Div headerMeta = new Div();
  private final Button headerNachtragenButton = new Button();
  private final Anchor printLink = new Anchor();
  private final Button printButton = new Button();
  private final Div anonymisiertNotice = new Div();
  private final Paragraph anonymisiertText = new Paragraph();
  private final Div notReachedBlock = new Div();
  private final Span notReachedTitle = new Span();
  private final Div notReachedList = new Div();
  private final ComboBox<LehrkraftPlan> lehrkraftFilter = new ComboBox<>();
  private final Checkbox stornierteToggle = new Checkbox();
  private final TextField searchField = new TextField();
  private final Div searchNotice = new Div();
  private final Span searchNoticeText = new Span();
  private final Div sections = new Div();

  private SprechtagAuswertung auswertung;
  private List<LehrkraftPlan> allPlans = List.of();
  private UUID sprechtagId;
  private UUID filterLehrkraft;
  // Deliberately not in the URL: a name as query parameter would end up in browser history and
  // server logs — exactly the data trace the Anonymisierung is meant to avoid.
  private String searchTerm = "";
  private boolean stornierteVisible;
  private boolean actionColumn;
  private boolean nachtragenPossible;
  private boolean ausfallPossible;

  AuswertungView(AuswertungPresenter presenter) {
    this.presenter = presenter;
    addClassName("auswertung");
    headerTitle.addClassName("auswertung__title");
    headerMeta.addClassName("auswertung__meta");
    sections.addClassName("auswertung__sections");
    add(
        createBreadcrumb(),
        createHeader(),
        createAnonymisiertNotice(),
        createNotReached(),
        createFilter(),
        createSearchNotice(),
        sections);
  }

  @Override
  public void setParameter(BeforeEvent event, String sprechtagId) {
    Optional<UUID> id = parseId(sprechtagId);
    Optional<SprechtagAuswertung> auswertung = id.flatMap(presenter::viewAuswertung);
    if (auswertung.isEmpty()) {
      event.rerouteToError(NotFoundException.class, "Sprechtag not found: " + sprechtagId);
      return;
    }
    // Vaadin reuses the same view instance when only the URL parameter changes. The filter
    // selection is to survive a Storno, but not the Sprechtag — otherwise the Auswertung of the
    // next Sprechtag would silently be filtered. The comparison is made with the field, not with
    // the String parameter of the same name — a UUID is never equal to a String, the selection
    // would otherwise fall at every navigation.
    if (!id.get().equals(this.sprechtagId)) {
      filterLehrkraft = null;
      stornierteVisible = false;
      searchTerm = "";
      searchField.clear();
    }
    this.sprechtagId = id.get();
    render(auswertung.get());
  }

  private void render(SprechtagAuswertung auswertung) {
    headerTitle.setText(auswertung.title());
    headerMeta.removeAll();
    headerMeta.add(new Span(Formats.dateLong(auswertung.date())));

    this.auswertung = auswertung;
    allPlans = auswertung.plans();
    actionColumn = presenter.hasActionColumn(auswertung);
    stornierteToggle.setVisible(presenter.hasStornierte(auswertung));
    stornierteToggle.setValue(stornierteVisible);
    nachtragenPossible = presenter.canNachtragen(auswertung);
    ausfallPossible = presenter.canRecordAusfall(auswertung);
    headerNachtragenButton.setVisible(nachtragenPossible);
    printLink.setVisible(presenter.canPrint(auswertung));
    presenter
        .anonymisierungNotice(auswertung)
        .ifPresentOrElse(
            date -> {
              anonymisiertText.setText(
                  getTranslation("auswertung.anonymisiert.text", Formats.dateLong(date)));
              anonymisiertNotice.setVisible(true);
            },
            () -> anonymisiertNotice.setVisible(false));
    renderNotReached(presenter.notReached(auswertung));
    // The filter selection is per-view state and is to survive a Storno: remembered, the items
    // swapped, the same Lehrkraft set again. If it is no longer in the plan, it stays "all".
    UUID selected = filterLehrkraft;
    lehrkraftFilter.setItems(allPlans);
    lehrkraftFilter.setValue(planWith(selected));
    renderSections();
  }

  /** Reloads the Auswertung — after a Storno the previous state is outdated. */
  private void reload() {
    presenter.viewAuswertung(sprechtagId).ifPresent(this::render);
  }

  private LehrkraftPlan planWith(UUID lehrkraftId) {
    if (lehrkraftId == null) {
      return null;
    }
    return allPlans.stream()
        .filter(plan -> plan.lehrkraftId().equals(lehrkraftId))
        .findFirst()
        .orElse(null);
  }

  private void onFilterChange(LehrkraftPlan selected) {
    filterLehrkraft = selected == null ? null : selected.lehrkraftId();
    renderSections();
  }

  private void onStornierteChange(boolean show) {
    stornierteVisible = show;
    renderSections();
  }

  private void onSearchChange(String term) {
    searchTerm = term;
    renderSections();
  }

  /** The notice on hidden stornierte matches switches "Stornierte anzeigen" on. */
  private void showStornierte() {
    stornierteToggle.setValue(true);
    onStornierteChange(true);
  }

  private void renderSections() {
    PlanDisplay display =
        presenter.display(allPlans, filterLehrkraft, searchTerm, stornierteVisible);
    sections.removeAll();
    display.plans().stream().map(this::createSection).forEach(sections::add);
    display
        .noMatchFor()
        .ifPresent(term -> sections.add(createNoMatch(term)));
    int hidden = display.hiddenStornierte();
    searchNotice.setVisible(hidden > 0);
    if (hidden > 0) {
      searchNoticeText.setText(
          hidden == 1
              ? getTranslation("auswertung.search.stornierte.one")
              : getTranslation("auswertung.search.stornierte.other", hidden));
    }
  }

  private Component createNoMatch(String term) {
    Div empty = new Div();
    empty.addClassName("auswertung__empty");
    empty.setText(getTranslation("auswertung.search.empty", term));
    return empty;
  }

  private Breadcrumb createBreadcrumb() {
    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("auswertung__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), OrganizerView.class);
    breadcrumb.addLink(
        getTranslation("manage-sprechtag.header.title"), ManageSprechtagView.class);
    breadcrumb.addCurrent(getTranslation("auswertung.breadcrumb.title"));
    return breadcrumb;
  }

  private Component createHeader() {
    Div header = new Div();
    header.addClassName("auswertung__header");
    Span eyebrow = new Span(getTranslation("auswertung.header.title"));
    eyebrow.addClassName("auswertung__eyebrow");

    Div actions = new Div();
    actions.addClassName("auswertung__header-actions");
    actions.add(createPrintLink(), createNachtragenButton());

    Div titleRow = new Div();
    titleRow.addClassName("auswertung__title-row");
    titleRow.add(headerTitle, actions);

    header.add(eyebrow, titleRow, headerMeta);
    return header;
  }

  /**
   * Download of the Tagespläne (Issue #120): always a ZIP with all Lehrkräfte, independent of
   * filter and search. The file comes into being only at the click, fresh from the database. Its
   * visibility is set by {@link #render(SprechtagAuswertung)}.
   */
  private Anchor createPrintLink() {
    printLink.addClassName("auswertung__print-link");
    printLink.setHref(
        DownloadHandler.fromInputStream(
            event -> {
              // The download runs outside the session lock; the id belongs to the UI and is read
              // under its lock, printing happens afterwards without it.
              AtomicReference<UUID> id = new AtomicReference<>();
              event.getUI().accessSynchronously(() -> id.set(sprechtagId));
              Optional<PrintedFile> printed = presenter.print(id.get());
              if (printed.isEmpty()) {
                return DownloadResponse.error(404);
              }
              PrintedFile file = printed.get();
              return new DownloadResponse(
                  new ByteArrayInputStream(file.content()),
                  file.name(),
                  file.mediaType(),
                  file.content().length);
            }),
        AttachmentType.DOWNLOAD);
    printButton.setText(getTranslation("auswertung.print.tagesplaene"));
    printButton.setIcon(VaadinIcon.DOWNLOAD_ALT.create());
    // The link carries focus and click; the button inside is only its shape.
    printButton.setTabIndex(-1);
    printLink.add(printButton);
    printLink.setVisible(false);
    return printLink;
  }

  /** Entry into the Nachtragen — only visible at a veröffentlichter Sprechtag. */
  private Button createNachtragenButton() {
    headerNachtragenButton.setText(getTranslation("auswertung.nachtragen.button"));
    headerNachtragenButton.addClassName("auswertung__nachtragen-button");
    headerNachtragenButton.setIcon(VaadinIcon.PLUS.create());
    headerNachtragenButton.addThemeVariants(ButtonVariant.PRIMARY);
    headerNachtragenButton.setVisible(false);
    headerNachtragenButton.addClickListener(
        event ->
            getUI().ifPresent(ui -> ui.navigate(NachtragenView.ROUTE + "/" + sprechtagId)));
    return headerNachtragenButton;
  }

  /**
   * Explains the Pseudonyme after the Aufbewahrungsfrist has expired (Issue #127). Deliberately
   * designed as information, not as a warning — it is the planned normal case. Only visible if the
   * presenter delivers a date.
   */
  private Component createAnonymisiertNotice() {
    anonymisiertNotice.addClassName("auswertung__anonymisiert");
    anonymisiertNotice.getElement().setAttribute("role", "note");
    anonymisiertNotice.setVisible(false);

    Span icon = new Span(VaadinIcon.INFO_CIRCLE_O.create());
    icon.addClassName("auswertung__anonymisiert-icon");

    Div texts = new Div();
    texts.addClassName("auswertung__anonymisiert-texts");
    Span title = new Span(getTranslation("auswertung.anonymisiert.title"));
    title.addClassName("auswertung__anonymisiert-title");
    anonymisiertText.addClassName("auswertung__anonymisiert-text");
    texts.add(title, anonymisiertText);

    anonymisiertNotice.add(icon, texts);
    return anonymisiertNotice;
  }

  /**
   * The work list for the telephone (Issue #110): one entry per message that has not reached its
   * Familie — independent of filter, search and "Stornierte anzeigen". Its visibility is set by
   * {@link #renderNotReached(List)}.
   */
  private Component createNotReached() {
    notReachedBlock.addClassName("auswertung__not-reached");
    notReachedBlock.getElement().setAttribute("role", "region");
    notReachedBlock
        .getElement()
        .setAttribute("aria-label", getTranslation("auswertung.not-reached.label"));
    notReachedBlock.setVisible(false);

    Span icon = new Span(VaadinIcon.ENVELOPE_O.create());
    icon.addClassName("auswertung__not-reached-icon");

    Div texts = new Div();
    texts.addClassName("auswertung__not-reached-texts");
    notReachedTitle.addClassName("auswertung__not-reached-title");
    Paragraph explanation = new Paragraph(getTranslation("auswertung.not-reached.text"));
    explanation.addClassName("auswertung__not-reached-text");
    notReachedList.addClassName("auswertung__not-reached-list");
    texts.add(notReachedTitle, explanation, notReachedList);

    notReachedBlock.add(icon, texts);
    return notReachedBlock;
  }

  private void renderNotReached(List<NotReached> entries) {
    notReachedBlock.setVisible(!entries.isEmpty());
    notReachedTitle.setText(getTranslation("auswertung.not-reached.title", entries.size()));
    notReachedList.removeAll();
    entries.stream().map(this::createNotReachedEntry).forEach(notReachedList::add);
  }

  private Component createNotReachedEntry(NotReached entry) {
    Div row = new Div();
    row.addClassName("auswertung__not-reached-entry");

    Span names =
        new Span(
            getTranslation(
                "auswertung.not-reached.names",
                entry.schuelerName(),
                entry.klasse(),
                String.join(", ", entry.elternNames())));
    names.addClassName("auswertung__not-reached-names");

    Span address = new Span(entry.email());
    address.addClassName("auswertung__not-reached-address");

    Span message =
        new Span(
            getTranslation(
                "auswertung.not-reached.message",
                getTranslation(presenter.messageKey(entry.type())),
                Formats.dateTimeShort(entry.timestamp())));
    message.addClassName("auswertung__not-reached-message");

    row.add(names, address, message);
    return row;
  }

  private Component createFilter() {
    Div filterRow = new Div();
    filterRow.addClassName("auswertung__filter");
    // The name search (Issue #121) is the entry for information by telephone and therefore stands
    // in front. Filtering happens already while typing, with a short delay — the name is often
    // spelled out.
    searchField.addClassName("auswertung__search");
    searchField.setLabel(getTranslation("auswertung.search.label"));
    searchField.setPlaceholder(getTranslation("auswertung.search.placeholder"));
    searchField.setPrefixComponent(VaadinIcon.SEARCH.create());
    searchField.setClearButtonVisible(true);
    searchField.setValueChangeMode(ValueChangeMode.LAZY);
    searchField.addValueChangeListener(
        event -> {
          if (event.isFromClient()) {
            onSearchChange(event.getValue());
          }
        });
    lehrkraftFilter.addClassName("auswertung__filter-select");
    lehrkraftFilter.setLabel(getTranslation("auswertung.filter.label"));
    lehrkraftFilter.setPlaceholder(getTranslation("auswertung.filter.all"));
    lehrkraftFilter.setClearButtonVisible(true);
    lehrkraftFilter.setItemLabelGenerator(LehrkraftPlan::displayName);
    lehrkraftFilter.addValueChangeListener(event -> onFilterChange(event.getValue()));
    // Stornierte Buchungen stand in the plan only on demand — there, to entfernen their Angaben
    // when the Familie demands it (Issue #129). Without stornierte ones the toggle does not exist.
    stornierteToggle.setLabel(getTranslation("auswertung.stornierte.label"));
    stornierteToggle.addClassName("auswertung__stornierte-toggle");
    stornierteToggle.setVisible(false);
    stornierteToggle.addValueChangeListener(
        event -> {
          if (event.isFromClient()) {
            onStornierteChange(event.getValue());
          }
        });
    filterRow.add(searchField, lehrkraftFilter, stornierteToggle);
    return filterRow;
  }

  /**
   * Notice below the filter row if the search matches stornierte Buchungen the toggle is hiding
   * right now — at a demand for information they are part of it. Only visible if the presenter
   * delivers a number.
   */
  private Component createSearchNotice() {
    searchNotice.addClassName("auswertung__search-notice");
    searchNotice.getElement().setAttribute("role", "status");
    searchNotice.setVisible(false);
    searchNoticeText.addClassName("auswertung__search-notice-text");
    Button show = new Button(getTranslation("auswertung.stornierte.label"));
    show.addClassName("auswertung__search-notice-button");
    show.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
    show.addClickListener(_ -> showStornierte());
    searchNotice.add(searchNoticeText, show);
    return searchNotice;
  }

  private Component createSection(LehrkraftPlan plan) {
    Div section = new Div();
    section.addClassName("auswertung__section");
    section.add(createSectionHead(plan), createSectionBody(plan));
    return section;
  }

  private Component createSectionHead(LehrkraftPlan plan) {
    Div head = new Div();
    head.addClassName("auswertung__section-head");

    Span name = new Span(plan.displayName());
    name.addClassName("auswertung__section-name");

    Span kuerzel = new Span(plan.kuerzel());
    kuerzel.addClassName("auswertung__section-kuerzel");

    Span count = new Span(countLabel(plan.count()));
    count.addClassName("auswertung__section-count");

    head.add(name, kuerzel, count);
    if (plan.entfallenCount() > 0) {
      head.add(createEntfallenNotice(plan.entfallenCount()));
    }
    if (ausfallPossible) {
      head.add(createAusfallButton(plan));
    }
    return head;
  }

  private Component createEntfallenNotice(int entfallenCount) {
    Span notice = new Span(entfallenLabel(entfallenCount));
    notice.addClassName("auswertung__section-entfallen");
    return notice;
  }

  private String entfallenLabel(int entfallenCount) {
    return entfallenCount == 1
        ? getTranslation("auswertung.section.entfallen.one")
        : getTranslation("auswertung.section.entfallen.other", entfallenCount);
  }

  private Component createAusfallButton(LehrkraftPlan plan) {
    Button button = new Button(getTranslation("auswertung.ausfall.button"));
    button.addClassName("auswertung__ausfall-button");
    button.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
    button.addClickListener(_ -> openAusfallDialog(plan));
    return button;
  }

  private void openAusfallDialog(LehrkraftPlan plan) {
    // The Auswertung is a read model and may be outdated — the same reasoning as for the Umbuchen
    // dialog. The dialog shows what the query port delivers right now.
    Offer offer = presenter.ausfallOffer(sprechtagId, plan.lehrkraftId());
    new AusfallDialog(plan.displayName(), offer, this::recordAusfall).open();
  }

  private void recordAusfall(List<UUID> terminIds) {
    AusfallOutcome outcome = presenter.recordAusfall(terminIds);
    if (outcome.isRefusal()) {
      SprechtagMessages.show(this, outcome.refusal());
    } else {
      Notification.show(
          getTranslation(
              "auswertung.ausfall.success",
              outcome.result().entfalleneTermine(),
              outcome.result().notifiedEmpfaenger()));
    }
    reload();
  }

  private String countLabel(int count) {
    if (count == 0) {
      return getTranslation("auswertung.section.empty");
    }
    return count == 1
        ? getTranslation("auswertung.section.count.one")
        : getTranslation("auswertung.section.count.other", count);
  }

  private Component createSectionBody(LehrkraftPlan plan) {
    List<BuchungRow> rows = presenter.visibleRows(plan, stornierteVisible);
    if (rows.isEmpty()) {
      Div empty = new Div();
      empty.addClassName("auswertung__section-empty");
      empty.setText(getTranslation("auswertung.section.empty"));
      return empty;
    }

    Div table = new Div();
    table.addClassName("auswertung__table");
    if (actionColumn) {
      table.addClassName("auswertung__table--with-action");
    }
    table.add(createTableHead());
    rows.stream().map(buchungRow -> createRow(plan, buchungRow)).forEach(table::add);
    return table;
  }

  private Component createTableHead() {
    Div head = new Div();
    head.addClassName("auswertung__row");
    head.addClassName("auswertung__row--head");
    head.add(
        headCell("auswertung.table.time"),
        headCell("auswertung.table.schueler"),
        headCell("auswertung.table.klasse"),
        headCell("auswertung.table.fach"),
        headCell("auswertung.table.eltern"),
        headCell("auswertung.table.notiz"));
    if (actionColumn) {
      head.add(headCell("auswertung.table.action"));
    }
    return head;
  }

  private Component headCell(String translationKey) {
    Span cell = new Span(getTranslation(translationKey));
    cell.addClassName("auswertung__head-cell");
    return cell;
  }

  private Component createRow(LehrkraftPlan plan, BuchungRow buchungRow) {
    Div row = new Div();
    row.addClassName("auswertung__row");
    if (buchungRow.storniert()) {
      row.addClassName("auswertung__row--storniert");
    }
    row.add(
        createTimeCell(buchungRow),
        cell(buchungRow.schuelerName(), "auswertung__cell--schueler"),
        cell(buchungRow.klasse(), "auswertung__cell--klasse"),
        cell(buchungRow.fach(), "auswertung__cell--fach"),
        cell(buchungRow.elternName(), "auswertung__cell--eltern"),
        createNotizCell(buchungRow));
    if (actionColumn) {
      row.add(createAction(plan, buchungRow));
    }
    return row;
  }

  /** The time stays the scan anchor; a stornierte row carries its state below it. */
  private Component createTimeCell(BuchungRow buchungRow) {
    Div cell = new Div();
    cell.addClassName("auswertung__cell");
    cell.addClassName("auswertung__cell--time");
    cell.add(new Span(Formats.time(buchungRow.startTime())));
    presenter
        .stateLabelKey(buchungRow)
        .ifPresent(
            key -> {
              Span label = new Span(getTranslation(key));
              label.addClassName("auswertung__row-state");
              cell.add(label);
            });
    return cell;
  }

  /**
   * The Notiz — or, if the Angaben are entfernt, the remark on it. The Notiz is empty then anyway,
   * and the remark explains the placeholders in the same row.
   */
  private Component createNotizCell(BuchungRow buchungRow) {
    Optional<String> remark =
        presenter
            .angabenEntferntNote(auswertung, buchungRow)
            .map(date -> getTranslation("auswertung.row.angaben-entfernt", Formats.dateLong(date)));
    if (remark.isPresent()) {
      Span cell = cell(remark.get(), "auswertung__cell--notiz");
      cell.addClassName("auswertung__cell--removed");
      return cell;
    }
    return cell(buchungRow.notiz() == null ? "" : buchungRow.notiz(), "auswertung__cell--notiz");
  }

  private Component createAction(LehrkraftPlan plan, BuchungRow buchungRow) {
    Div action = new Div();
    action.addClassName("auswertung__cell");
    action.addClassName("auswertung__cell--action");
    if (presenter.canStornieren(auswertung, buchungRow)) {
      action.add(createUmbuchenButton(plan, buchungRow), createStornoButton(plan, buchungRow));
    }
    if (presenter.canAngabenEntfernen(auswertung, buchungRow)) {
      action.add(createAngabenEntfernenButton(plan, buchungRow));
    }
    return action;
  }

  private Button createAngabenEntfernenButton(LehrkraftPlan plan, BuchungRow buchungRow) {
    Button angabenEntfernen = new Button(VaadinIcon.ERASER.create());
    angabenEntfernen.addClassName("auswertung__angaben-entfernen");
    angabenEntfernen.addThemeVariants(
        ButtonVariant.TERTIARY, ButtonVariant.ERROR, ButtonVariant.SMALL);
    angabenEntfernen.setAriaLabel(getTranslation("auswertung.angaben-entfernen.button"));
    angabenEntfernen.setTooltipText(getTranslation("auswertung.angaben-entfernen.button"));
    angabenEntfernen.addClickListener(_ -> openAngabenEntfernenDialog(plan, buchungRow));
    return angabenEntfernen;
  }

  private void openAngabenEntfernenDialog(LehrkraftPlan plan, BuchungRow buchungRow) {
    new AngabenEntfernenDialog(
            buchungRow.schuelerName(),
            buchungRow.elternName(),
            Formats.time(buchungRow.startTime()),
            plan.displayName(),
            () -> angabenEntfernen(buchungRow))
        .open();
  }

  private void angabenEntfernen(BuchungRow buchungRow) {
    Optional<Message> refusal = presenter.angabenEntfernen(buchungRow.buchungId());
    if (refusal.isPresent()) {
      SprechtagMessages.show(this, refusal.get());
    } else {
      Notification.show(
          getTranslation("auswertung.angaben-entfernen.success", buchungRow.schuelerName()));
    }
    reload();
  }

  private Button createUmbuchenButton(LehrkraftPlan plan, BuchungRow buchungRow) {
    Button umbuchen = new Button(VaadinIcon.EXCHANGE.create());
    umbuchen.addClassName("auswertung__umbuchen");
    umbuchen.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
    umbuchen.setAriaLabel(getTranslation("auswertung.umbuchen.button"));
    umbuchen.setTooltipText(getTranslation("auswertung.umbuchen.button"));
    umbuchen.addClickListener(_ -> openUmbuchenDialog(plan, buchungRow));
    return umbuchen;
  }

  private Button createStornoButton(LehrkraftPlan plan, BuchungRow buchungRow) {
    Button storno = new Button(VaadinIcon.CLOSE_SMALL.create());
    storno.addClassName("auswertung__storno");
    storno.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR, ButtonVariant.SMALL);
    storno.setAriaLabel(getTranslation("auswertung.storno.button"));
    storno.setTooltipText(getTranslation("auswertung.storno.button"));
    storno.addClickListener(_ -> openStornoDialog(plan, buchungRow));
    return storno;
  }

  private void openStornoDialog(LehrkraftPlan plan, BuchungRow buchungRow) {
    new BuchungStornierenDialog(
            buchungRow.schuelerName(),
            Formats.time(buchungRow.startTime()),
            plan.displayName(),
            angabenEntfernen -> stornieren(buchungRow, angabenEntfernen))
        .open();
  }

  private void stornieren(BuchungRow buchungRow, boolean angabenEntfernen) {
    Optional<Message> refusal = presenter.stornieren(buchungRow.buchungId(), angabenEntfernen);
    if (refusal.isPresent()) {
      SprechtagMessages.show(this, refusal.get());
    } else {
      Notification.show(
          getTranslation(presenter.stornoSuccessKey(angabenEntfernen), buchungRow.schuelerName()));
    }
    reload();
  }

  private void openUmbuchenDialog(LehrkraftPlan plan, BuchungRow buchungRow) {
    // The Auswertung is a read model and may be outdated: between rendering the row and the click
    // the Buchung can have been storniert or umgebucht elsewhere. The same catch as in
    // stornieren()/umbuchen() — otherwise the click would crash instead of showing a message.
    List<SlotOption> options;
    try {
      options = presenter.buchbareSlots(buchungRow.buchungId());
    } catch (RuntimeException error) {
      SprechtagMessages.show(this, SprechtagMessages.messageFor(error));
      reload();
      return;
    }
    new UmbuchenDialog(
            buchungRow.schuelerName(),
            plan.displayName(),
            options,
            newTerminId -> umbuchen(buchungRow, newTerminId))
        .open();
  }

  private void umbuchen(BuchungRow buchungRow, UUID newTerminId) {
    Optional<Message> refusal = presenter.umbuchen(buchungRow.buchungId(), newTerminId);
    if (refusal.isPresent()) {
      SprechtagMessages.show(this, refusal.get());
    } else {
      Notification.show(getTranslation("auswertung.umbuchen.success", buchungRow.schuelerName()));
    }
    reload();
  }

  private Span cell(String text, String modifier) {
    Span cell = new Span(text);
    cell.addClassName("auswertung__cell");
    cell.addClassName(modifier);
    return cell;
  }

  private Optional<UUID> parseId(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
