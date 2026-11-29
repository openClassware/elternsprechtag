package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.formlayout.FormLayout.FormRow;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.renderer.TextRenderer;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.Breadcrumb;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.FormPanel;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import jakarta.annotation.security.RolesAllowed;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Route(value = EditSprechtagView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/edit-sprechtag-view.css")
public class EditSprechtagView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = "sprechtag";

  private final EditSprechtagPresenter presenter;
  private final Binder<SprechtagForm> binder = new Binder<>(SprechtagForm.class);

  private UUID editingId;
  private Breadcrumb breadcrumb;
  private H2 headerTitle;
  private Button createButton;
  private Button entwurfButton;

  private TextField title;
  private TextField location;
  private TextArea description;
  private TextArea schulkontakt;
  private DatePicker datePicker;
  private ComboBox<Integer> slotInMinutes;
  private TimePicker startTime;
  private TimePicker endTime;
  private CheckboxGroup<KlasseOption> klassen;
  private IntegerField erinnerungLeadTime;
  private IntegerField anmeldefrist;

  private FormRow linkRow;
  private Paragraph linkNotice;
  private TextField shareLink;
  private Anchor openLink;

  /** Names for ids — what the converter between selection and form needs. */
  private final Map<UUID, KlasseOption> klassenById = new LinkedHashMap<>();

  EditSprechtagView(EditSprechtagPresenter presenter) {
    this.presenter = presenter;
    addClassName("edit-sprechtag-view");
    add(
        createHeader(),
        createGeneralInfoPanel(),
        createTimingPanel(),
        createKlassenPanel(),
        createAccessTokenPanel(),
        createBottomButtonBar());
    configureBinder();
    // Only here: Anmeldefrist and date lie in different panels, both have to exist already.
    showHelpTexts();
  }

  private void configureBinder() {
    binder
        .forField(title)
        .asRequired(getTranslation("edit-sprechtag.validation.title-required"))
        .bind(SprechtagForm::getTitle, SprechtagForm::setTitle);
    binder.forField(location).bind(SprechtagForm::getLocation, SprechtagForm::setLocation);
    binder
        .forField(description)
        .bind(SprechtagForm::getDescription, SprechtagForm::setDescription);
    binder
        .forField(schulkontakt)
        .asRequired(getTranslation("edit-sprechtag.validation.schulkontakt-required"))
        .bind(SprechtagForm::getSchulkontakt, SprechtagForm::setSchulkontakt);
    binder
        .forField(datePicker)
        .asRequired(getTranslation("edit-sprechtag.validation.date-required"))
        .bind(SprechtagForm::getDate, SprechtagForm::setDate);
    binder
        .forField(startTime)
        .asRequired(getTranslation("edit-sprechtag.validation.start-time-required"))
        .bind(SprechtagForm::getStart, SprechtagForm::setStart);
    binder
        .forField(endTime)
        .asRequired(getTranslation("edit-sprechtag.validation.end-time-required"))
        .bind(SprechtagForm::getEnd, SprechtagForm::setEnd);

    // Required field: without a Slotdauer no Termine can be formed (`ABDECKUNG.md` line 95). The
    // selection can be emptied, and without this line the Veröffentlichen ran into a
    // NullPointerException.
    binder
        .forField(slotInMinutes)
        .asRequired(getTranslation("edit-sprechtag.validation.slot-required"))
        .bind(SprechtagForm::getSlotInMinutes, SprechtagForm::setSlotInMinutes);

    // Offered as a number like the Anmeldefrist, stored is still one of the fixed options (#106).
    binder
        .forField(erinnerungLeadTime)
        .asRequired(getTranslation("edit-sprechtag.validation.erinnerung-required"))
        .withValidator(
            ErinnerungLeadTime::isAllowed,
            getTranslation(
                "edit-sprechtag.validation.erinnerung-range", ErinnerungLeadTime.maxDays()))
        .withConverter(ErinnerungLeadTime::ofDays, ErinnerungLeadTime::daysBefore)
        .bind(
            SprechtagForm::getErinnerungLeadTime, SprechtagForm::setErinnerungLeadTime);

    // Required field with range: a typing error (40 instead of 4) is to be noticed here and not
    // only at the refusal of the domain.
    binder
        .forField(anmeldefrist)
        .asRequired(getTranslation("edit-sprechtag.validation.anmeldefrist-required"))
        .withValidator(
            Anmeldefrist::isAllowed,
            getTranslation(
                "edit-sprechtag.validation.anmeldefrist-range", Anmeldefrist.MAX_DAYS))
        .bind(SprechtagForm::getAnmeldefristDays, SprechtagForm::setAnmeldefristDays);

    // The user interface selects Klassen as options, the form carries their ids: the names belong
    // to the Schulorganisation and have no business in the Sprechtag.
    binder
        .forField(klassen)
        .withValidator(
            selected -> selected != null && !selected.isEmpty(),
            getTranslation("edit-sprechtag.validation.klasse-required"))
        .withConverter(this::toIds, this::toOptions)
        .bind(SprechtagForm::getKlasseIds, SprechtagForm::setKlasseIds);

    binder.withValidator(
        form ->
            form.getStart() == null
                || form.getEnd() == null
                || form.getEnd().isAfter(form.getStart()),
        getTranslation("edit-sprechtag.validation.end-after-start"));
  }

  private Set<UUID> toIds(Set<KlasseOption> selection) {
    return selection.stream()
        .map(KlasseOption::id)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  /**
   * Fills the Klassen selection. Which Klassen are in it is decided by the use case — it includes
   * the already selected ones, also stillgelegte.
   */
  private void showKlassen(Set<UUID> alreadySelected) {
    List<KlasseOption> options =
        presenter.selectableKlassen(alreadySelected == null ? Set.of() : alreadySelected);
    klassenById.clear();
    options.forEach(option -> klassenById.put(option.id(), option));
    klassen.setItems(options);
  }

  /**
   * A Klasse that does not exist at all any more falls out of the selection. That stays the only
   * case: stillgelegte Klassen are still offered by {@link #showKlassen(Set)}, otherwise the form
   * would take them away from the Sprechtag at the next save without comment.
   */
  private Set<KlasseOption> toOptions(Set<UUID> ids) {
    return ids.stream()
        .map(klassenById::get)
        .filter(Objects::nonNull)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  @Override
  public void setParameter(BeforeEvent event, @OptionalParameter String sprechtagId) {
    if (sprechtagId == null) {
      return; // create mode
    }
    Optional<UUID> id = parseId(sprechtagId);
    Optional<SprechtagForm> form = id.flatMap(presenter::loadForm);
    if (form.isEmpty()) {
      event.rerouteToError(NotFoundException.class, "Sprechtag not found: " + sprechtagId);
      return;
    }
    editingId = id.get();
    // Before reading, not after: the converter below looks the ids up in `klassenById`, and what is
    // missing there would silently fall out of the Sprechtag at the next save.
    showKlassen(form.get().getKlasseIds());
    binder.readBean(form.get());
    showLink(form.get().getAccessToken());
    if (form.get().isRahmenFrozen()) {
      freezeRahmen();
    }
    breadcrumb.setCurrentText(getTranslation("edit-sprechtag.breadcrumb.title-edit"));
    headerTitle.setText(getTranslation("edit-sprechtag.header.title-edit"));
    // In edit mode the main button only saves — a status change runs through the management and its
    // own ways. That "Speichern" once veröffentlichte at the same time was the way by which an
    // abgesagter Sprechtag could be revived (`ABDECKUNG.md` line 93).
    createButton.setText(getTranslation("edit-sprechtag.button.save"));
    entwurfButton.setVisible(false);
  }

  /**
   * Takes date, Zeitfenster, Slotdauer and Klassen out of the input and writes the reason next to
   * it (`ABDECKUNG.md` lines 87–89). The refusal of the aggregate on saving remains nevertheless —
   * it is the truth, this here is the courtesy: the Organizer should not even type what would be
   * rejected anyway.
   */
  private void freezeRahmen() {
    datePicker.setReadOnly(true);
    startTime.setReadOnly(true);
    endTime.setReadOnly(true);
    slotInMinutes.setReadOnly(true);
    klassen.setReadOnly(true);
    datePicker.setHelperText(getTranslation("edit-sprechtag.timing.frozen"));
    klassen.setHelperText(getTranslation("edit-sprechtag.timing.frozen"));
  }

  private Optional<UUID> parseId(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** Saves without touching the status: create as Entwurf or write back. */
  private void save() {
    SprechtagForm form = new SprechtagForm();
    if (!binder.writeBeanIfValid(form)) {
      return;
    }
    try {
      presenter.save(editingId, form);
      navigateToOrganizerView();
    } catch (RuntimeException error) {
      SprechtagMessages.show(this, SprechtagMessages.messageFor(error));
    }
  }

  /** Creates and veröffentlicht in one go — only reachable in create mode. */
  private void createAndVeroeffentlichen() {
    SprechtagForm form = new SprechtagForm();
    if (!binder.writeBeanIfValid(form)) {
      return;
    }
    presenter
        .createAndVeroeffentlichen(form)
        .forEach(message -> SprechtagMessages.show(this, message));
    navigateToOrganizerView();
  }

  private void navigateToOrganizerView() {
    getUI().ifPresent(ui -> ui.navigate(OrganizerView.ROUTE));
  }

  /**
   * The link for Eltern. The token comes into being only with the Entwurf and never changes
   * afterwards (#117) — a new Sprechtag therefore has no link yet, only the notice where it will
   * appear.
   */
  private Component createAccessTokenPanel() {
    FormPanel panel = new FormPanel();
    panel.setTitle(getTranslation("edit-sprechtag.zugang.title"));
    panel.setDescription(getTranslation("edit-sprechtag.zugang.description"));
    FormLayout formLayout = panel.getFormLayout();

    linkNotice = new Paragraph(getTranslation("edit-sprechtag.zugang.link-pending"));
    linkNotice.addClassName("edit-sprechtag-view__link-notice");

    shareLink = new TextField();
    shareLink.setLabel(getTranslation("edit-sprechtag.field.link.label"));
    shareLink.setReadOnly(true);
    shareLink.setHelperText(getTranslation("edit-sprechtag.field.link.helper"));

    linkRow = new FormRow();
    linkRow.add(shareLink, 2);
    Button copyLinkButton = new Button();
    copyLinkButton.setIcon(VaadinIcon.COPY.create());
    copyLinkButton.setText(getTranslation("edit-sprechtag.button.copy-link"));
    copyLinkButton.addClickListener(
        _ ->
            getUI()
                .ifPresent(
                    ui ->
                        ui.getPage()
                            .executeJs("navigator.clipboard.writeText($0)", shareLink.getValue())));

    // The link carries focus and click; the button inside is only its shape — as with the printing
    // in the Auswertung. A real link instead of `window.open`, so that no popup blocker gets in
    // between.
    Button openLinkButton = new Button();
    openLinkButton.setIcon(VaadinIcon.EXTERNAL_LINK.create());
    openLinkButton.setText(getTranslation("edit-sprechtag.button.open-link"));
    openLinkButton.setTabIndex(-1);
    openLink = new Anchor();
    openLink.setTarget(AnchorTarget.BLANK);
    openLink.setTitle(getTranslation("edit-sprechtag.button.open-link.title"));
    openLink.addClassName("edit-sprechtag-view__zugangs-link");
    openLink.add(openLinkButton);

    // One column for both buttons: depending on the width the form has three or four columns, and
    // individually the second button would wrap alone into the next line.
    Div linkActions = new Div(copyLinkButton, openLink);
    linkActions.addClassName("edit-sprechtag-view__link-actions");
    linkRow.add(linkActions, 1);

    formLayout.add(linkNotice, linkRow);
    showLink(null);
    return panel;
  }

  /**
   * The share link comes from the configured public address, not from the address bar of the
   * Organizer — that one can be an internal one (Issue #109). "Öffnen" stays relative: it is the
   * look of the Organizer from their own network.
   */
  private void showLink(String token) {
    linkNotice.setVisible(token == null);
    linkRow.setVisible(token != null);
    if (token != null) {
      openLink.setHref("/" + ElternsprechtagView.ROUTE + "/" + token);
      shareLink.setValue(presenter.zugangsLink(token));
    }
  }

  private Component createKlassenPanel() {
    FormPanel panel = new FormPanel();
    panel.setTitle(getTranslation("edit-sprechtag.klassen.title"));
    panel.setDescription(getTranslation("edit-sprechtag.klassen.description"));

    klassen = new CheckboxGroup<>();
    showKlassen(Set.of());
    klassen.setHelperText(getTranslation("edit-sprechtag.klassen.helper", 0));
    klassen.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);
    klassen.setRenderer(new TextRenderer<>(KlasseOption::name));
    klassen.addValueChangeListener(
        e ->
            klassen.setHelperText(
                getTranslation("edit-sprechtag.klassen.helper", e.getValue().size())));
    panel.getFormLayout().add(klassen);

    return panel;
  }

  private Component createGeneralInfoPanel() {
    FormPanel panel = new FormPanel();
    panel.setTitle(getTranslation("edit-sprechtag.general.title"));
    panel.setDescription(getTranslation("edit-sprechtag.general.description"));

    FormRow firstRow = new FormRow();
    title = new TextField();
    title.setLabel(getTranslation("edit-sprechtag.field.title.label"));
    title.setRequiredIndicatorVisible(true);
    title.setSizeFull();
    title.setPlaceholder(getTranslation("edit-sprechtag.field.title.placeholder"));

    firstRow.add(title, 2);

    FormRow secondRow = new FormRow();
    location = new TextField();
    location.setLabel(getTranslation("edit-sprechtag.field.location.label"));
    location.setPlaceholder(getTranslation("edit-sprechtag.field.location.placeholder"));
    secondRow.add(location, 2);

    FormRow thirdRow = new FormRow();
    description = new TextArea();
    description.setLabel(getTranslation("edit-sprechtag.field.description.label"));
    description.setPlaceholder(getTranslation("edit-sprechtag.field.description.placeholder"));
    description.setMinRows(3);
    thirdRow.add(description, 2);

    FormRow fourthRow = new FormRow();
    schulkontakt = new TextArea();
    schulkontakt.setLabel(getTranslation("edit-sprechtag.field.schulkontakt.label"));
    schulkontakt.setPlaceholder(getTranslation("edit-sprechtag.field.schulkontakt.placeholder"));
    schulkontakt.setHelperText(getTranslation("edit-sprechtag.field.schulkontakt.helper"));
    schulkontakt.setRequiredIndicatorVisible(true);
    schulkontakt.setMinRows(3);
    schulkontakt.setMaxLength(1000);
    fourthRow.add(schulkontakt, 2);

    FormLayout formLayout = panel.getFormLayout();
    formLayout.add(firstRow, secondRow, thirdRow, fourthRow);

    return panel;
  }

  /**
   * Erinnerung and Anmeldefrist — both in days before the Sprechtag, therefore in the timing panel
   * after the date their help texts are calculated from.
   */
  private FormRow createDaysBeforeRow() {
    erinnerungLeadTime = new IntegerField();
    erinnerungLeadTime.setLabel(getTranslation("edit-sprechtag.field.erinnerung.label"));
    erinnerungLeadTime.setMin(0);
    erinnerungLeadTime.setMax(ErinnerungLeadTime.maxDays());
    erinnerungLeadTime.setStepButtonsVisible(true);
    erinnerungLeadTime.setRequiredIndicatorVisible(true);
    erinnerungLeadTime.setValue(ErinnerungLeadTime.KEINE.daysBefore());
    erinnerungLeadTime.addValueChangeListener(_ -> showHelpTexts());
    anmeldefrist = new IntegerField();
    anmeldefrist.setLabel(getTranslation("edit-sprechtag.field.anmeldefrist.label"));
    anmeldefrist.setMin(0);
    anmeldefrist.setMax(Anmeldefrist.MAX_DAYS);
    anmeldefrist.setStepButtonsVisible(true);
    anmeldefrist.setRequiredIndicatorVisible(true);
    anmeldefrist.setValue(Anmeldefrist.DEFAULT.daysBefore());
    anmeldefrist.addValueChangeListener(_ -> showHelpTexts());
    FormRow row = new FormRow();
    row.add(erinnerungLeadTime, anmeldefrist);
    return row;
  }

  /**
   * Writes the calculated day below Erinnerung and Anmeldefrist — as soon as a date is selected,
   * and anew at every change of date, start, Erinnerung or Anmeldefrist. The calculation is
   * delivered by the presenter.
   */
  private void showHelpTexts() {
    if (erinnerungLeadTime == null
        || anmeldefrist == null
        || datePicker == null
        || startTime == null) {
      return; // still under construction
    }
    LocalDate date = datePicker.getValue();
    erinnerungLeadTime.setHelperText(
        translate(presenter.erinnerungHelpText(date, erinnerungLeadTime.getValue())));
    anmeldefrist.setHelperText(
        translate(
            presenter.anmeldefristHelpText(
                date, startTime.getValue(), anmeldefrist.getValue())));
  }

  private String translate(Optional<EditSprechtagPresenter.HelpText> helpText) {
    return helpText
        .map(help -> getTranslation(help.key(), help.parameters()))
        .orElse(null);
  }

  private Component createTimingPanel() {
    FormPanel panel = new FormPanel();
    panel.setTitle(getTranslation("edit-sprechtag.timing.title"));
    panel.setDescription(getTranslation("edit-sprechtag.timing.description"));
    FormLayout formLayout = panel.getFormLayout();
    FormRow firstRow = new FormRow();

    datePicker = new DatePicker();
    datePicker.setLabel(getTranslation("edit-sprechtag.field.date.label"));
    datePicker.setRequiredIndicatorVisible(true);
    datePicker.addValueChangeListener(_ -> showHelpTexts());

    slotInMinutes = new ComboBox<>();
    slotInMinutes.setLabel(getTranslation("edit-sprechtag.field.slot.label"));
    slotInMinutes.setItems(5, 10, 15, 20, 25, 30);
    slotInMinutes.setValue(15);
    slotInMinutes.setItemLabelGenerator(
        minutes -> getTranslation("edit-sprechtag.slot.item", minutes));
    slotInMinutes.setRenderer(
        new TextRenderer<>(minutes -> getTranslation("edit-sprechtag.slot.item", minutes)));

    firstRow.add(datePicker, slotInMinutes);

    startTime = new TimePicker();
    startTime.setLabel(getTranslation("edit-sprechtag.field.start-time.label"));
    startTime.setRequiredIndicatorVisible(true);
    startTime.addValueChangeListener(_ -> showHelpTexts());

    endTime = new TimePicker();
    endTime.setLabel(getTranslation("edit-sprechtag.field.end-time.label"));
    endTime.setRequiredIndicatorVisible(true);

    FormRow secondRow = new FormRow();
    secondRow.add(startTime, endTime);

    formLayout.add(firstRow, secondRow, createDaysBeforeRow());
    return panel;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("edit-sprechtag-view__header");
    breadcrumb = new Breadcrumb();
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), OrganizerView.class);
    breadcrumb.addCurrent(getTranslation("edit-sprechtag.breadcrumb.title"));
    headerTitle = new H2(getTranslation("edit-sprechtag.header.title"));
    header.add(breadcrumb, headerTitle);
    return header;
  }

  private Div createBottomButtonBar() {
    Div buttonBar = new Div();
    buttonBar.addClassName("edit-sprechtag-view__bottom-button-bar");
    buttonBar.add(createCancelButton(), createSaveAsEntwurfButton(), createCreateButton());
    return buttonBar;
  }

  private Button createCreateButton() {
    createButton = new Button();
    createButton.setText(getTranslation("edit-sprechtag.button.create"));
    createButton.setIcon(VaadinIcon.CHECK.create());
    createButton.setThemeVariants(ButtonVariant.PRIMARY);
    // In create mode this button veröffentlicht; in edit mode it only saves (see setParameter).
    // Both cases stand together here because it is the same button.
    createButton.addClickListener(
        _ -> {
          if (editingId == null) {
            createAndVeroeffentlichen();
          } else {
            save();
          }
        });
    return createButton;
  }

  private Button createSaveAsEntwurfButton() {
    entwurfButton = new Button();
    entwurfButton.setText(getTranslation("edit-sprechtag.button.entwurf"));
    entwurfButton.addClassName("edit-sprechtag-view__entwurf-button");
    entwurfButton.addClickListener(_ -> save());
    return entwurfButton;
  }

  private Button createCancelButton() {
    Button button = new Button();
    button.setText(getTranslation("edit-sprechtag.button.cancel"));
    button.setThemeVariants(ButtonVariant.TERTIARY);
    button.addClickListener(_ -> navigateToOrganizerView());
    return button;
  }
}
