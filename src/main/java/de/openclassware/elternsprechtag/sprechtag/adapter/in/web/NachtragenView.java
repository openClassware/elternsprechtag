package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.EmailRepetition.Match;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.NachtragenPresenter.SprechtagHeader;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SelectionRow;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.Breadcrumb;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.LehrkraftCard;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SlotLegend;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.StepHeader;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.TerminGrid;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException;
import jakarta.annotation.security.RolesAllowed;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Organizer Nachtragen: the Organizer makes the Buchung on behalf of a Familie that has no Buchung
 * yet — the same sequence as the Eltern route ({@link ElternsprechtagView}), only behind the login
 * and in the application layout. A view of its own instead of a mode at the Eltern view: the two
 * access levels (anonymous by token vs. logged-in Organizer) mean two view classes in Vaadin.
 *
 * <p>Built from the same components as the Eltern view ({@code components} package) and uses the
 * same {@link BuchungsvorgangSession} cart unchanged.
 */
@Route(value = NachtragenView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/elternsprechtag-view.css")
@CssImport("./styles/nachtragen-view.css")
public class NachtragenView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = "nachtragen";

  private final NachtragenPresenter presenter;

  private UUID sprechtagId;
  private SprechtagHeader sprechtag;

  private TextField elternName;
  private TextField schuelerName;
  private EmailField elternEmail;
  private EmailField emailRepetition;

  /**
   * Only after it has been left for the first time does the repetition field report a mismatch at
   * the field.
   */
  private boolean repetitionTouched;

  private Checkbox stellvertreteradresseToggle;
  private Select<KlasseOption> klasse;

  private Div footerStatus;
  private Button buchenButton;

  /**
   * "Cart" + decision logic; Vaadin-free and unit-tested — unchanged as in {@link
   * ElternsprechtagView}.
   */
  private final BuchungsvorgangSession session = new BuchungsvorgangSession();

  private Div lehrkraftList;
  private Div summaryContainer;

  NachtragenView(NachtragenPresenter presenter) {
    this.presenter = presenter;
    addClassName("nachtragen-view");
  }

  @Override
  public void setParameter(BeforeEvent event, String sprechtagId) {
    removeAll();
    Optional<UUID> id = parseId(sprechtagId);
    Optional<SprechtagHeader> loaded = id.flatMap(presenter::loadSprechtag);
    if (loaded.isEmpty()) {
      event.rerouteToError(NotFoundException.class, "Sprechtag not found: " + sprechtagId);
      return;
    }
    this.sprechtagId = id.get();
    add(createBreadcrumb(), createBuchungCard(loaded.get()));
  }

  private Component createBuchungCard(SprechtagHeader sprechtag) {
    this.sprechtag = sprechtag;
    session.reset(List.of());

    Div card = new Div();
    card.addClassName("elternsprechtag-view__card");

    Div body = new Div();
    body.addClassName("elternsprechtag-view__body");
    body.add(createAngaben(sprechtag), createBuchung(sprechtag), createSelection());

    card.add(createHead(sprechtag), body, createFooter());

    refreshLehrkraefte();
    refreshSummary();
    refreshFooter();
    return card;
  }

  private Div createHead(SprechtagHeader sprechtag) {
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
    if (sprechtag.location() != null && !sprechtag.location().isBlank()) {
      meta.add(metaItem(VaadinIcon.MAP_MARKER, sprechtag.location()));
    }
    head.add(meta);

    Paragraph intro = new Paragraph(getTranslation("nachtragen.intro"));
    intro.addClassName("elternsprechtag-view__intro");
    head.add(intro);

    return head;
  }

  private Component createAngaben(SprechtagHeader sprechtag) {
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
    if (presenter.isStellvertreteradresseAvailable()) {
      section.add(createStellvertreteradresseToggle());
    }
    return section;
  }

  /**
   * Toggle for Familien without an e-mail address of their own: inserts the configured
   * Stellvertreteradresse and locks the field as long as it is active; the repetition is then left
   * out, because a configured address cannot be mistyped. Whether it appears at all has already
   * been decided by the presenter — the view only asks for it.
   */
  private Component createStellvertreteradresseToggle() {
    stellvertreteradresseToggle =
        new Checkbox(getTranslation("nachtragen.stellvertreteradresse.label"));
    stellvertreteradresseToggle.addClassName("nachtragen-view__stellvertreteradresse-toggle");
    stellvertreteradresseToggle.getElement().getThemeList().add("switch");
    stellvertreteradresseToggle.setHelperText(
        getTranslation("nachtragen.stellvertreteradresse.helper"));
    stellvertreteradresseToggle.addValueChangeListener(
        event -> onStellvertreteradresseChanged(event.getValue()));
    return stellvertreteradresseToggle;
  }

  private void onStellvertreteradresseChanged(boolean active) {
    repetitionTouched = false;
    emailRepetition.clear();
    emailRepetition.setVisible(!active);
    if (active) {
      elternEmail.setValue(presenter.stellvertreteradresse());
      elternEmail.setReadOnly(true);
    } else {
      elternEmail.setReadOnly(false);
      elternEmail.clear();
    }
    onEmailChanged();
  }

  /** A change at one of the two fields checks the repetition anew. */
  private void onEmailChanged() {
    emailRepetition.setInvalid(repetitionTouched && match() == Match.DIFFERENT);
    refreshFooter();
  }

  /**
   * With an active Stellvertreteradresse toggle there is no repetition — it counts as fulfilled.
   */
  private Match match() {
    if (stellvertreteradresseToggle != null && stellvertreteradresseToggle.getValue()) {
      return Match.EQUAL;
    }
    return EmailRepetition.compare(elternEmail.getValue(), emailRepetition.getValue());
  }

  private Component createBuchung(SprechtagHeader sprechtag) {
    Div section = new Div();
    section.addClassName("elternsprechtag-view__section");

    Div stepHead = new Div();
    stepHead.addClassName("elternsprechtag-view__step-head");
    stepHead.add(
        new StepHeader(2, getTranslation("elternsprechtag.lehrkraft.step-title")),
        new SlotLegend());
    section.add(stepHead);

    Paragraph hint =
        new Paragraph(getTranslation("elternsprechtag.termin.hint", sprechtag.slotInMinutes()));
    hint.addClassName("elternsprechtag-view__slot-hint");
    section.add(hint);

    lehrkraftList = new Div();
    lehrkraftList.addClassName("elternsprechtag-view__lehrkraft-list");
    section.add(lehrkraftList);

    return section;
  }

  private Component createSelection() {
    Div section = new Div();
    section.addClassName("elternsprechtag-view__section");
    section.add(new StepHeader(3, getTranslation("elternsprechtag.summary.step-title")));

    summaryContainer = new Div();
    summaryContainer.addClassName("elternsprechtag-view__summary-container");
    section.add(summaryContainer);

    return section;
  }

  private void onKlasseChanged() {
    session.reset(loadOptions());
    refreshAfterSelectionChange();
  }

  private List<LehrkraftOption> loadOptions() {
    KlasseOption selected = klasse.getValue();
    return selected == null
        ? List.of()
        : presenter.loadLehrkraftOptions(sprechtagId, selected.id());
  }

  private Component placeholder(String translationKey) {
    Div placeholder = new Div();
    placeholder.addClassName("elternsprechtag-view__placeholder");
    placeholder.setText(getTranslation(translationKey));
    return placeholder;
  }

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

    Div panel = new Div();
    panel.addClassName("elternsprechtag-view__summary");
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
    Angaben angaben =
        new Angaben(
            schuelerName.getValue().trim(),
            klasse.getValue().name(),
            elternName.getValue().trim(),
            elternEmail.getValue().trim());
    NachtragenRequest request =
        new NachtragenRequest(angaben.eltern(), angaben.schueler(), angaben.email(), toWuensche());

    try {
      int count = presenter.nachtragen(request);
      showConfirmation(count, angaben);
    } catch (TerminVergebenException conflict) {
      showError("nachtragen.footer.conflict");
      handleConflict();
    } catch (ZeitkonfliktException zeitkonflikt) {
      showError("nachtragen.footer.zeitkonflikt");
      handleConflict();
    } catch (SprechtagNotVeroeffentlichtException notVeroeffentlicht) {
      showError("nachtragen.footer.not-veroeffentlicht");
    }
  }

  private List<NachtragenWunsch> toWuensche() {
    return session.toWuensche().stream()
        .map(
            wunsch ->
                new NachtragenWunsch(wunsch.lehrauftragId(), wunsch.terminId(), wunsch.notiz()))
        .toList();
  }

  private void showError(String translationKey) {
    Notification notification = Notification.show(getTranslation(translationKey));
    notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
  }

  private void handleConflict() {
    session.reload(loadOptions());
    refreshAfterSelectionChange();
  }

  private record Angaben(String schueler, String klasseName, String eltern, String email) {}

  private void showConfirmation(int count, Angaben angaben) {
    removeAll();
    Div card = new Div();
    card.addClassName("elternsprechtag-view__card");
    card.add(createSuccessBanner(count), createConfirmHead(), createConfirmBody(angaben, count));
    add(createBreadcrumb(), card);
  }

  private Div createConfirmHead() {
    Div head = new Div();
    head.addClassName("elternsprechtag-view__head");
    H1 title = new H1(sprechtag.title());
    title.addClassName("elternsprechtag-view__title");
    head.add(title);

    Div meta = new Div();
    meta.addClassName("elternsprechtag-view__meta");
    meta.add(metaItem(VaadinIcon.CALENDAR, Formats.dateLong(sprechtag.date())));
    head.add(meta);
    return head;
  }

  private Component createSuccessBanner(int count) {
    Div banner = new Div();
    banner.addClassName("elternsprechtag-view__confirm-success");

    Span icon = new Span(VaadinIcon.CHECK_CIRCLE.create());
    icon.addClassName("elternsprechtag-view__confirm-success-icon");

    Div texts = new Div();
    texts.addClassName("elternsprechtag-view__confirm-success-text");
    H1 title = new H1(getTranslation("nachtragen.success.title"));
    title.addClassName("elternsprechtag-view__confirm-success-title");
    Paragraph description =
        new Paragraph(getTranslation("nachtragen.success.description", countLabel(count)));
    description.addClassName("elternsprechtag-view__confirm-success-desc");
    texts.add(title, description);

    banner.add(icon, texts);
    return banner;
  }

  private Component createConfirmBody(Angaben angaben, int count) {
    Div body = new Div();
    body.addClassName("elternsprechtag-view__body");
    body.add(createEmpfaenger(angaben), createGebuchteTermine(count), createBackButton());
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
    Span title = new Span(getTranslation("nachtragen.confirm.termine.title"));
    title.addClassName("elternsprechtag-view__summary-title");
    Span countLabel = new Span(countLabel(count));
    countLabel.addClassName("elternsprechtag-view__summary-count");
    head.add(title, countLabel);
    panel.add(head);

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

  private Component createBackButton() {
    Div wrapper = new Div();
    wrapper.addClassName("nachtragen-view__back");
    Button back = new Button(getTranslation("nachtragen.confirm.back"));
    back.addThemeVariants(ButtonVariant.TERTIARY);
    back.addClickListener(
        event ->
            getUI().ifPresent(ui -> ui.navigate(AuswertungView.ROUTE + "/" + sprechtagId)));
    wrapper.add(back);
    return wrapper;
  }

  private Breadcrumb createBreadcrumb() {
    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("nachtragen-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), OrganizerView.class);
    breadcrumb.addLink(
        getTranslation("manage-sprechtag.header.title"), ManageSprechtagView.class);
    breadcrumb.addCurrent(getTranslation("nachtragen.breadcrumb.title"));
    return breadcrumb;
  }

  private void refreshFooter() {
    if (footerStatus == null) {
      return;
    }
    int count = session.selectionCount();
    buchenButton.setEnabled(buchungValid());
    buchenButton.setText(
        count == 0
            ? getTranslation("nachtragen.footer.button.empty")
            : getTranslation("nachtragen.footer.button", countLabel(count)));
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

  private boolean emailValid() {
    return !elternEmail.getValue().isBlank() && !elternEmail.isInvalid();
  }

  private Component metaItem(VaadinIcon icon, String text) {
    Div item = new Div();
    item.addClassName("elternsprechtag-view__meta-item");
    item.add(icon.create(), new Span(text));
    return item;
  }

  private Optional<UUID> parseId(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
