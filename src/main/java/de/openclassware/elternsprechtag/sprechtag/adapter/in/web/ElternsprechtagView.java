package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;


import de.openclassware.elternsprechtag.sprechtag.adapter.ZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.EmailRepetition.Match;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.PageLayout;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.PublicSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.domain.ElternBuchungClosedException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SelectionRow;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.LehrkraftCard;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SlotLegend;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.StepHeader;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.TerminGrid;
import java.util.List;
import java.util.UUID;

@Route(value = ElternsprechtagView.ROUTE, layout = PageLayout.class)
@AnonymousAllowed
@CssImport("./styles/elternsprechtag-view.css")
public class ElternsprechtagView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = ZugangsLink.PATH;

  private final ElternsprechtagPresenter presenter;

  private PublicSprechtag sprechtag;

  /** The token from the link — to check the Zugang anew after a rejection. */
  private String accessToken;

  private TextField elternName;
  private TextField schuelerName;
  private EmailField elternEmail;
  private EmailField emailRepetition;

  /**
   * Only after it has been left for the first time does the repetition field report a mismatch at
   * the field.
   */
  private boolean repetitionTouched;

  private Select<KlasseOption> klasse;

  private Div footerStatus;
  private Button buchenButton;

  /** "Cart" + decision logic; Vaadin-free and unit-tested. */
  private final BuchungsvorgangSession session = new BuchungsvorgangSession();

  private Div lehrkraftList;
  private Div summaryContainer;

  ElternsprechtagView(ElternsprechtagPresenter presenter) {
    this.presenter = presenter;
    addClassName("elternsprechtag-view");
  }

  @Override
  public void setParameter(BeforeEvent event, @OptionalParameter String token) {
    accessToken = token;
    showZugang();
  }

  private void showZugang() {
    removeAll();
    ElternsprechtagPresenter.ZugangResult result = presenter.checkZugang(accessToken);
    switch (result.zugang()) {
      case BUCHBAR -> add(createHeader(), createBuchungCard(result.sprechtag()));
      case HINWEISSEITE ->
          add(createHeader(), createHinweisseite(result.sprechtag(), result.hinweisseite()));
      case NICHT_VERFUEGBAR ->
          add(
              createMessage(
                  "elternsprechtag.nicht-verfuegbar.title",
                  "elternsprechtag.nicht-verfuegbar.description"));
    }
  }

  private Component createHeader() {
    Div header = new Div();
    header.addClassName("elternsprechtag-header");

    Span name = new Span(presenter.getSchoolname());
    name.addClassName("elternsprechtag-header__school");

    header.add(name);
    return header;
  }

  /** Single card holding the Sprechtag head plus all Buchung steps and the footer. */
  private Component createBuchungCard(PublicSprechtag sprechtag) {
    this.sprechtag = sprechtag;
    session.reset(List.of());

    Div card = new Div();
    card.addClassName("elternsprechtag-view__card");

    Div body = new Div();
    body.addClassName("elternsprechtag-view__body");
    body.add(createAngaben(sprechtag), createBuchung(sprechtag), createSelection());

    card.add(createInfo(sprechtag), body, createFooter());

    refreshLehrkraefte();
    refreshSummary();
    refreshFooter();
    return card;
  }

  /**
   * After the Anmeldeschluss (#123), after the Sprechtag and after the Absage (#131): which
   * Sprechtag is meant and, as the main statement, the Schulkontakt. No location, no Klassen, no
   * Lehrkräfte, no information on Buchungen. The texts are selected by the presenter.
   */
  private Component createHinweisseite(
      PublicSprechtag sprechtag, ElternsprechtagPresenter.Hinweisseite texts) {
    Div card = new Div();
    card.addClassName("elternsprechtag-view__card");

    H1 title = new H1(getTranslation(texts.titleKey()));
    title.addClassName("elternsprechtag-view__hinweisseite-title");

    Div body = new Div();
    body.addClassName("elternsprechtag-view__body");
    body.addClassName("elternsprechtag-view__body--hinweisseite");

    Paragraph notice = new Paragraph(getTranslation(texts.noticeKey()));
    notice.addClassName("elternsprechtag-view__hinweisseite-text");
    Paragraph contactIntro = new Paragraph(getTranslation(texts.contactKey()));
    contactIntro.addClassName("elternsprechtag-view__hinweisseite-text");

    // Line breaks of the maintained Schulkontakt are kept — by CSS (pre-line), not by <br>.
    Div schulkontakt = new Div();
    schulkontakt.addClassName("elternsprechtag-view__schulkontakt");
    schulkontakt.setText(sprechtag.schulkontakt());

    body.add(notice, contactIntro, schulkontakt);
    card.add(title, createHead(sprechtag, false, false), body);
    return card;
  }

  private Component createInfo(PublicSprechtag sprechtag) {
    return createHead(sprechtag, true, true);
  }

  /**
   * Sprechtag head (title + meta), shared by Buchung, confirmation and Hinweisseite. Only for the
   * Buchen are the Anmeldeschluss (#177), the intro line and the description added. The location is
   * only needed by those who still go there — the Hinweisseite leaves it out (#131).
   */
  private Div createHead(
      PublicSprechtag sprechtag, boolean withBuchungText, boolean withLocation) {
    Div head = new Div();
    head.addClassName("elternsprechtag-view__head");

    H1 title = new H1(sprechtag.title());
    title.addClassName("elternsprechtag-view__title");
    head.add(title);

    Div meta = new Div();
    meta.addClassName("elternsprechtag-view__meta");
    meta.add(
        metaItem(VaadinIcon.CALENDAR, Formats.dateLong(sprechtag.date())),
        metaItem(
            VaadinIcon.CLOCK,
            Formats.time(sprechtag.start()) + "–" + Formats.time(sprechtag.end())));
    if (withLocation && sprechtag.location() != null && !sprechtag.location().isBlank()) {
      meta.add(metaItem(VaadinIcon.MAP_MARKER, sprechtag.location()));
    }
    if (withBuchungText) {
      ElternsprechtagPresenter.Text anmeldeschluss = presenter.anmeldeschluss(sprechtag);
      meta.add(
          metaItem(
              VaadinIcon.HOURGLASS,
              getTranslation(anmeldeschluss.key(), anmeldeschluss.parameters())));
    }
    head.add(meta);

    if (withBuchungText) {
      Paragraph intro = new Paragraph(getTranslation("elternsprechtag.intro"));
      intro.addClassName("elternsprechtag-view__intro");
      head.add(intro);

      if (sprechtag.description() != null && !sprechtag.description().isBlank()) {
        Paragraph description = new Paragraph(sprechtag.description());
        description.addClassName("elternsprechtag-view__description");
        head.add(description);
      }
    }

    return head;
  }

  private Component createAngaben(PublicSprechtag sprechtag) {
    Div section = new Div();
    section.addClassName("elternsprechtag-view__section");
    section.add(new StepHeader(1, getTranslation("elternsprechtag.angaben.step-title")));

    elternName = new TextField(getTranslation("elternsprechtag.angaben.name.label"));
    elternName.setPlaceholder(getTranslation("elternsprechtag.angaben.name.placeholder"));
    elternName.setRequiredIndicatorVisible(true);
    elternName.setValueChangeMode(ValueChangeMode.EAGER);
    elternName.addValueChangeListener(event -> refreshFooter());

    schuelerName = new TextField(getTranslation("elternsprechtag.angaben.schueler.label"));
    schuelerName.setPlaceholder(getTranslation("elternsprechtag.angaben.schueler.placeholder"));
    schuelerName.setRequiredIndicatorVisible(true);
    schuelerName.setValueChangeMode(ValueChangeMode.EAGER);
    schuelerName.addValueChangeListener(event -> refreshFooter());

    elternEmail = new EmailField(getTranslation("elternsprechtag.angaben.email.label"));
    elternEmail.setPlaceholder(getTranslation("elternsprechtag.angaben.email.placeholder"));
    elternEmail.setHelperText(getTranslation("elternsprechtag.angaben.email.helper"));
    elternEmail.setRequiredIndicatorVisible(true);
    elternEmail.setErrorMessage(getTranslation("elternsprechtag.angaben.email.error"));
    elternEmail.setClearButtonVisible(true);
    elternEmail.setValueChangeMode(ValueChangeMode.EAGER);
    elternEmail.addValueChangeListener(event -> onEmailChanged());

    repetitionTouched = false;
    emailRepetition =
        new EmailField(getTranslation("elternsprechtag.angaben.email-repetition.label"));
    emailRepetition.setRequiredIndicatorVisible(true);
    emailRepetition.setErrorMessage(
        getTranslation("elternsprechtag.angaben.email-repetition.error"));
    emailRepetition.setClearButtonVisible(true);
    emailRepetition.setManualValidation(true);
    emailRepetition.setValueChangeMode(ValueChangeMode.EAGER);
    emailRepetition.addValueChangeListener(event -> onEmailChanged());
    emailRepetition.addBlurListener(
        event -> {
          repetitionTouched = true;
          onEmailChanged();
        });

    klasse = new Select<>();
    klasse.setLabel(getTranslation("elternsprechtag.angaben.klasse.label"));
    klasse.setPlaceholder(getTranslation("elternsprechtag.angaben.klasse.placeholder"));
    klasse.setItemLabelGenerator(KlasseOption::name);
    klasse.setItems(sprechtag.klassen());
    klasse.setRequiredIndicatorVisible(true);
    klasse.addValueChangeListener(event -> onKlasseChanged());

    FormLayout form = new FormLayout();
    form.addClassName("elternsprechtag-view__form");
    form.setResponsiveSteps(
        new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("640px", 2));
    form.add(elternName, schuelerName, elternEmail, emailRepetition, klasse);

    section.add(form);
    return section;
  }

  /** A change at one of the two fields checks the repetition anew. */
  private void onEmailChanged() {
    emailRepetition.setInvalid(repetitionTouched && match() == Match.DIFFERENT);
    refreshFooter();
  }

  private Match match() {
    return EmailRepetition.compare(elternEmail.getValue(), emailRepetition.getValue());
  }

  /**
   * Step 2: the Lehrkräfte of the Klasse as a single-column list. The Termin grid of the opened
   * Lehrkraft is placed directly behind its card on rendering, so that selection and Termine are
   * read as one block.
   */
  private Component createBuchung(PublicSprechtag sprechtag) {
    Div section = new Div();
    section.addClassName("elternsprechtag-view__section");

    Div stepHead = new Div();
    stepHead.addClassName("elternsprechtag-view__step-head");
    stepHead.add(
        new StepHeader(2, getTranslation("elternsprechtag.lehrkraft.step-title")),
        new SlotLegend());
    section.add(stepHead);

    // Above the list, not below: the sentence carries the message that several Buchungen are
    // possible and would stay unread below a long list with an opened grid.
    Paragraph hint =
        new Paragraph(getTranslation("elternsprechtag.termin.hint", sprechtag.slotInMinutes()));
    hint.addClassName("elternsprechtag-view__slot-hint");
    section.add(hint);

    lehrkraftList = new Div();
    lehrkraftList.addClassName("elternsprechtag-view__lehrkraft-list");
    section.add(lehrkraftList);

    return section;
  }

  /** Step 3: the selected Termine as a check before submitting. */
  private Component createSelection() {
    Div section = new Div();
    section.addClassName("elternsprechtag-view__section");
    section.add(new StepHeader(3, getTranslation("elternsprechtag.summary.step-title")));

    summaryContainer = new Div();
    summaryContainer.addClassName("elternsprechtag-view__summary-container");
    section.add(summaryContainer);

    return section;
  }

  /**
   * Reacts to the choice of the Klasse: loads the real Lehrkräfte/Termine and discards the
   * selection.
   */
  private void onKlasseChanged() {
    session.reset(loadOptions());
    refreshAfterSelectionChange();
  }

  private List<LehrkraftOption> loadOptions() {
    KlasseOption selected = klasse.getValue();
    return selected == null
        ? List.of()
        : presenter.loadLehrkraftOptions(sprechtag.id(), selected.id());
  }

  /** Dashed notice box for an empty area. */
  private Component placeholder(String translationKey) {
    Div placeholder = new Div();
    placeholder.addClassName("elternsprechtag-view__placeholder");
    placeholder.setText(getTranslation(translationKey));
    return placeholder;
  }

  /**
   * Renders the Lehrkraft list together with the Termin grid of the opened Lehrkraft and returns
   * its entry — or {@code null} if none is opened.
   */
  private Component refreshLehrkraefte() {
    lehrkraftList.removeAll();
    if (!session.hasOptions()) {
      lehrkraftList.add(placeholder("elternsprechtag.lehrkraft.placeholder"));
      return null;
    }
    Component opened = null;
    for (LehrkraftOption lehrkraft : session.options()) {
      Div item = new Div();
      item.addClassName("elternsprechtag-view__lehrkraft-item");
      item.add(createLehrkraftCard(lehrkraft));
      if (session.isActive(lehrkraft)) {
        item.addClassName("elternsprechtag-view__lehrkraft-item--open");
        item.add(createSlotPanel(lehrkraft));
        opened = item;
      }
      lehrkraftList.add(item);
    }
    return opened;
  }

  private Component createLehrkraftCard(LehrkraftOption lehrkraft) {
    boolean selected =
        session.isActive(lehrkraft) || session.isSelected(lehrkraft.lehrauftragId());
    SlotOption selectedSlot = session.selectedSlot(lehrkraft.lehrauftragId());
    return new LehrkraftCard(
        lehrkraft,
        selected,
        session.availability(lehrkraft) != BuchungsvorgangSession.Availability.BUCHBAR,
        selectedSlot,
        () -> {
          session.setActive(lehrkraft);
          refreshLehrkraefte();
        });
  }

  /** Termin grid of the opened Lehrkraft; sits in the list directly behind its card. */
  private Component createSlotPanel(LehrkraftOption lehrkraft) {
    UUID lehrauftragId = lehrkraft.lehrauftragId();
    return new TerminGrid(
        lehrkraft.slots(),
        availabilityOf(lehrkraft),
        this::stateOf,
        this::selectSlot,
        this::deselectSlot,
        session.notiz(lehrauftragId),
        session.isSelected(lehrauftragId),
        notizText -> {
          session.setNotiz(lehrauftragId, notizText);
          refreshSummary();
        });
  }

  private TerminGrid.Availability availabilityOf(LehrkraftOption lehrkraft) {
    return switch (session.availability(lehrkraft)) {
      case BUCHBAR -> TerminGrid.Availability.BUCHBAR;
      case NONE_BUCHBAR -> TerminGrid.Availability.NONE_BUCHBAR;
      case NO_TERMINE -> TerminGrid.Availability.NO_TERMINE;
    };
  }

  private TerminGrid.SlotState stateOf(SlotOption slot) {
    return switch (session.slotState(slot)) {
      case BUCHBAR -> TerminGrid.SlotState.BUCHBAR;
      case NOT_BUCHBAR -> TerminGrid.SlotState.NOT_BUCHBAR;
      case SELECTED -> TerminGrid.SlotState.SELECTED;
      case ZEITKONFLIKT -> TerminGrid.SlotState.ZEITKONFLIKT;
    };
  }

  private void selectSlot(SlotOption slot) {
    session.select(slot);
    refreshAfterSelectionChange();
  }

  private void deselectSlot() {
    session.deselect();
    refreshAfterSelectionChange();
  }

  private void refreshAfterSelectionChange() {
    refreshLehrkraefte();
    refreshSummary();
    refreshFooter();
  }

  /** Jumps to the Lehrkraft of a selection row: opens it and scrolls its card into view. */
  private void jumpTo(LehrkraftOption lehrkraft) {
    session.setActive(lehrkraft);
    Component opened = refreshLehrkraefte();
    if (opened != null) {
      opened.getElement().scrollIntoView();
    }
  }

  private void refreshSummary() {
    summaryContainer.removeAll();
    if (!session.hasSelection()) {
      Div placeholder = new Div();
      placeholder.addClassName("elternsprechtag-view__placeholder");
      placeholder.setText(getTranslation("elternsprechtag.summary.placeholder"));
      summaryContainer.add(placeholder);
      return;
    }

    // Without a head of its own: the step already carries the title, the number is in the footer.
    Div panel = new Div();
    panel.addClassName("elternsprechtag-view__summary");

    // Render in Lehrkraft order, not in selection order.
    for (LehrkraftOption lehrkraft : session.options()) {
      SlotOption slot = session.selectedSlot(lehrkraft.lehrauftragId());
      if (slot != null) {
        panel.add(createSummaryRow(lehrkraft, slot));
      }
    }
    summaryContainer.add(panel);
  }

  private String countLabel(int count) {
    return count == 1
        ? getTranslation("elternsprechtag.summary.count.one")
        : getTranslation("elternsprechtag.summary.count.other", count);
  }

  private Component createSummaryRow(LehrkraftOption lehrkraft, SlotOption slot) {
    return new SelectionRow(
        lehrkraft,
        slot,
        session.notiz(lehrkraft.lehrauftragId()),
        () -> jumpTo(lehrkraft),
        () -> {
          session.remove(lehrkraft.lehrauftragId());
          refreshAfterSelectionChange();
        });
  }

  private Component createFooter() {
    Div footer = new Div();
    footer.addClassName("elternsprechtag-view__footer");

    footerStatus = new Div();
    footerStatus.addClassName("elternsprechtag-view__footer-status");

    buchenButton = new Button();
    buchenButton.setIcon(VaadinIcon.ARROW_RIGHT.create());
    buchenButton.setIconAfterText(true);
    buchenButton.addThemeVariants(ButtonVariant.PRIMARY);
    buchenButton.addClickListener(event -> submit());

    footer.add(footerStatus, buchenButton);
    return footer;
  }

  private void submit() {
    if (!buchungValid()) {
      return;
    }
    // Snapshot before removeAll(): the confirmation card renders from these values, not from the
    // form that is already emptied by then.
    Angaben angaben =
        new Angaben(
            schuelerName.getValue().trim(),
            klasse.getValue().name(),
            elternName.getValue().trim(),
            elternEmail.getValue().trim());
    BuchungRequest request =
        new BuchungRequest(
            angaben.eltern(), angaben.schueler(), angaben.email(), session.toWuensche());

    try {
      int count = presenter.buchen(request);
      showConfirmation(count, angaben);
    } catch (TerminVergebenException conflict) {
      Notification notification =
          Notification.show(getTranslation("elternsprechtag.footer.conflict"));
      notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
      handleConflict();
    } catch (ElternBuchungClosedException closed) {
      // Between opening and submitting, the Anmeldeschluss has passed or the Sprechtag has been
      // abgesagt. Afterwards the page shows what the link still yields now.
      Notification notification =
          Notification.show(getTranslation("elternsprechtag.footer.anmeldung-beendet"));
      notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
      showZugang();
    }
  }

  /**
   * After a conflict: reload the options and throw Slots that have become invalid out of the
   * selection.
   */
  private void handleConflict() {
    session.reload(loadOptions());
    refreshAfterSelectionChange();
  }

  /** The submitted form values; outlasts the emptying of the form. */
  private record Angaben(String schueler, String klasseName, String eltern, String email) {}

  /**
   * Confirmation card in the style of the Buchung page: success banner, Sprechtag head, Empfänger,
   * Termine.
   */
  private void showConfirmation(int count, Angaben angaben) {
    removeAll();
    Div card = new Div();
    card.addClassName("elternsprechtag-view__card");
    card.add(
        createSuccessBanner(count),
        createHead(sprechtag, false, true),
        createConfirmBody(angaben, count));
    add(createHeader(), card);
  }

  private Component createSuccessBanner(int count) {
    Div banner = new Div();
    banner.addClassName("elternsprechtag-view__confirm-success");

    Span icon = new Span(VaadinIcon.CHECK_CIRCLE.create());
    icon.addClassName("elternsprechtag-view__confirm-success-icon");

    Div texts = new Div();
    texts.addClassName("elternsprechtag-view__confirm-success-text");
    H1 title = new H1(getTranslation("elternsprechtag.success.title"));
    title.addClassName("elternsprechtag-view__confirm-success-title");
    Paragraph description =
        new Paragraph(getTranslation("elternsprechtag.success.description", countLabel(count)));
    description.addClassName("elternsprechtag-view__confirm-success-desc");
    texts.add(title, description);

    banner.add(icon, texts);
    return banner;
  }

  private Component createConfirmBody(Angaben angaben, int count) {
    Div body = new Div();
    body.addClassName("elternsprechtag-view__body");
    body.add(createEmpfaenger(angaben), createGebuchteTermine(count));
    return body;
  }

  private Component createEmpfaenger(Angaben angaben) {
    Div empfaenger = new Div();
    empfaenger.addClassName("elternsprechtag-view__confirm-recipient");

    Div forLine = new Div();
    forLine.addClassName("elternsprechtag-view__confirm-for");
    forLine.setText(
        getTranslation("elternsprechtag.confirm.for", angaben.schueler(), angaben.klasseName()));

    Div elternLine = new Div();
    elternLine.addClassName("elternsprechtag-view__confirm-eltern");
    elternLine.setText(getTranslation("elternsprechtag.confirm.eltern", angaben.eltern()));

    // Future tense: the mail goes out asynchronously after the commit, so it is on its way on
    // rendering.
    Div mailLine = new Div();
    mailLine.addClassName("elternsprechtag-view__confirm-mail");
    mailLine.setText(getTranslation("elternsprechtag.confirm.mail", angaben.email()));

    empfaenger.add(forLine, elternLine, mailLine);
    return empfaenger;
  }

  private Component createGebuchteTermine(int count) {
    Div panel = new Div();
    panel.addClassName("elternsprechtag-view__summary");

    Div head = new Div();
    head.addClassName("elternsprechtag-view__summary-head");
    Span title = new Span(getTranslation("elternsprechtag.confirm.termine.title"));
    title.addClassName("elternsprechtag-view__summary-title");
    Span countLabel = new Span(countLabel(count));
    countLabel.addClassName("elternsprechtag-view__summary-count");
    head.add(title, countLabel);
    panel.add(head);

    // In Lehrkraft order, like the selection summary — only static (without removing).
    for (LehrkraftOption lehrkraft : session.options()) {
      SlotOption slot = session.selectedSlot(lehrkraft.lehrauftragId());
      if (slot != null) {
        panel.add(createConfirmRow(lehrkraft, slot));
      }
    }
    return panel;
  }

  private Component createConfirmRow(LehrkraftOption lehrkraft, SlotOption slot) {
    return new SelectionRow(lehrkraft, slot, session.notiz(lehrkraft.lehrauftragId()), null, null);
  }

  private void refreshFooter() {
    if (footerStatus == null) {
      return;
    }
    int count = session.selectionCount();
    buchenButton.setEnabled(buchungValid());
    buchenButton.setText(
        count == 0
            ? getTranslation("elternsprechtag.footer.button.empty")
            : getTranslation("elternsprechtag.footer.button", countLabel(count)));
    footerStatus.setText(footerStatusText(count));
  }

  private String footerStatusText(int count) {
    if (count == 0) {
      return getTranslation("elternsprechtag.footer.empty");
    }
    String selected = getTranslation("elternsprechtag.footer.selected", countLabel(count));
    if (!namesFilled()) {
      return selected + " — " + getTranslation("elternsprechtag.footer.blocker.angaben");
    }
    if (!emailValid()) {
      return selected + " — " + getTranslation("elternsprechtag.footer.blocker.email");
    }
    if (match() == Match.EMPTY) {
      return selected + " — " + getTranslation("elternsprechtag.footer.blocker.email-repetition");
    }
    if (match() == Match.DIFFERENT) {
      return selected + " — " + getTranslation("elternsprechtag.footer.blocker.email-mismatch");
    }
    if (klasse.getValue() == null) {
      return selected + " — " + getTranslation("elternsprechtag.footer.blocker.klasse");
    }
    return selected;
  }

  private boolean buchungValid() {
    return session.hasSelection()
        && namesFilled()
        && emailValid()
        && match() == Match.EQUAL
        && klasse.getValue() != null;
  }

  private boolean namesFilled() {
    return !elternName.getValue().isBlank() && !schuelerName.getValue().isBlank();
  }

  /**
   * E-mail is required and must satisfy the format; {@link EmailField} checks the pattern itself.
   */
  private boolean emailValid() {
    return !elternEmail.getValue().isBlank() && !elternEmail.isInvalid();
  }

  private Component metaItem(VaadinIcon icon, String text) {
    Div item = new Div();
    item.addClassName("elternsprechtag-view__meta-item");
    item.add(icon.create(), new Span(text));
    return item;
  }

  private Component createMessage(String titleKey, String descriptionKey) {
    Div message = new Div();
    message.addClassName("elternsprechtag-view__message");
    H1 title = new H1(getTranslation(titleKey));
    title.addClassName("elternsprechtag-view__message-title");
    Paragraph description = new Paragraph(getTranslation(descriptionKey));
    description.addClassName("elternsprechtag-view__message-description");
    message.add(title, description);
    return message;
  }
}
