package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.layout.Breadcrumb;
import de.openclassware.elternsprechtag.layout.MainLayout;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.LehrkraeftePresenter.FachRow;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.LehrkraeftePresenter.KlasseEntry;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.LehrkraeftePresenter.Verdeckt;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrauftraegeStilllegenDialog;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Refusal;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The page of one Lehrkraft: name and Kürzel, changeable, and their Lehraufträge — one line per
 * Fach with the Klassen as plain text. Klassen are added to a Fach in bulk through a selection that
 * opens under the line; stillgelegt is a dialog with the Klassen of the Fach. Paging between the
 * Lehrkräfte goes through the selection on top and the two buttons at the right edge. A stillgelegte
 * Lehrkraft can be opened as well — to be reaktiviert, not to be changed.
 */
@Route(value = LehrkraftView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class LehrkraftView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = "stammdaten/lehrkraft";

  private final LehrkraeftePresenter presenter;
  private final Div content = new Div();

  private UUID id;

  /** The Fächer whose Klassen selection is open — view state, the presenter keeps none. */
  private final Set<UUID> expanded = new HashSet<>();

  /** Fächer chosen with "Fach hinzufügen" that have no Lehrauftrag yet, in the order chosen. */
  private final Map<UUID, FachItem> opened = new LinkedHashMap<>();

  LehrkraftView(LehrkraeftePresenter presenter) {
    this.presenter = presenter;
    addClassName("stammdaten-view");
    content.addClassName("stammdaten-view__detail");
    add(content);
  }

  @Override
  public void setParameter(BeforeEvent event, String lehrkraftId) {
    Optional<UUID> parsed = parseId(lehrkraftId);
    if (parsed.isEmpty() || presenter.find(parsed.get()).isEmpty()) {
      event.rerouteToError(NotFoundException.class, "Lehrkraft not found: " + lehrkraftId);
      return;
    }
    if (!parsed.get().equals(id)) {
      // The same view instance may be reused when paging to another Lehrkraft.
      expanded.clear();
      opened.clear();
    }
    id = parsed.get();
    render();
  }

  private void render() {
    LehrkraftItem lehrkraft = presenter.find(id).orElseThrow();
    String name = LehrkraeftePresenter.displayName(lehrkraft);

    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("stammdaten-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), KlassenView.OVERVIEW_ROUTE);
    breadcrumb.addLink(getTranslation("stammdaten.lehrkraefte.breadcrumb"), LehrkraefteView.ROUTE);
    breadcrumb.addCurrent(name);

    Div header = new Div(new H2(name), new StillgelegtBadge(lehrkraft.stillgelegt()));
    header.addClassName("stammdaten-view__header");

    Div facts = new Div();
    facts.addClassName("stammdaten-view__facts");
    facts.add(
        fact("stammdaten.lehrkraefte.field.first-name", lehrkraft.firstName()),
        fact("stammdaten.lehrkraefte.field.last-name", lehrkraft.lastName()),
        fact("stammdaten.lehrkraefte.field.kuerzel", lehrkraft.kuerzel()));

    Button action;
    if (lehrkraft.stillgelegt()) {
      action = new Button(getTranslation("stammdaten.action.reaktivieren"));
      action.setIcon(VaadinIcon.ARROW_BACKWARD.create());
      action.addClickListener(
          _ -> {
            StammdatenMessages.show(this, presenter.reaktivieren(lehrkraft));
            render();
          });
    } else {
      action = new Button(getTranslation("stammdaten.action.change"));
      action.setIcon(VaadinIcon.EDIT.create());
      action.addClickListener(_ -> openChangeDialog(lehrkraft));
    }
    action.addThemeVariants(ButtonVariant.PRIMARY);
    Div actions = new Div(action);
    actions.addClassName("stammdaten-view__detail-actions");

    content.removeAll();
    content.add(
        breadcrumb,
        createNavigation(lehrkraft),
        header,
        facts,
        actions,
        createLehrauftraege(lehrkraft));
  }

  // --- Paging between the Lehrkräfte -----------------------------------------------------------

  private Div createNavigation(LehrkraftItem current) {
    List<LehrkraftItem> all = presenter.all();
    int index = -1;
    for (int i = 0; i < all.size(); i++) {
      if (all.get(i).id().equals(current.id())) {
        index = i;
      }
    }

    ComboBox<LehrkraftItem> select = new ComboBox<>();
    select.addClassName("lehrkraft-nav__select");
    select.setAriaLabel(getTranslation("stammdaten.lehrauftraege.nav.select"));
    select.setPlaceholder(getTranslation("stammdaten.lehrauftraege.nav.select"));
    select.setItems(all);
    select.setItemLabelGenerator(LehrkraftView::label);
    if (index >= 0) {
      select.setValue(all.get(index));
    }
    select.addValueChangeListener(
        event -> {
          if (event.isFromClient() && event.getValue() != null) {
            open(event.getValue().id());
          }
        });

    Button previous = new Button(getTranslation("stammdaten.lehrauftraege.nav.previous"));
    previous.setIcon(VaadinIcon.ARROW_LEFT.create());
    previous.addClassName("lehrkraft-nav__previous");
    previous.setEnabled(index > 0);
    if (index > 0) {
      UUID target = all.get(index - 1).id();
      previous.addClickListener(_ -> open(target));
    }

    Button next = new Button(getTranslation("stammdaten.lehrauftraege.nav.next"));
    next.setIcon(VaadinIcon.ARROW_RIGHT.create());
    next.setIconAfterText(true);
    next.addClassName("lehrkraft-nav__next");
    next.setEnabled(index >= 0 && index < all.size() - 1);
    if (index >= 0 && index < all.size() - 1) {
      UUID target = all.get(index + 1).id();
      next.addClickListener(_ -> open(target));
    }

    // Previous and next stand at the right edge (the select takes the space left of them).
    Div nav = new Div(select, previous, next);
    nav.addClassName("lehrkraft-nav");
    return nav;
  }

  private void open(UUID lehrkraftId) {
    getUI().ifPresent(ui -> ui.navigate(LehrkraftView.class, lehrkraftId.toString()));
  }

  private static String label(LehrkraftItem lehrkraft) {
    return LehrkraeftePresenter.displayName(lehrkraft) + " (" + lehrkraft.kuerzel() + ")";
  }

  // --- Lehraufträge: one line per Fach -----------------------------------------------------------

  private Div createLehrauftraege(LehrkraftItem lehrkraft) {
    Div section = new Div();
    section.addClassName("lehrauftraege");
    section.add(new H3(getTranslation("stammdaten.lehrauftraege.title")));

    if (lehrkraft.stillgelegt()) {
      Button reaktivieren = new Button(getTranslation("stammdaten.lehrauftraege.lehrkraft-reaktivieren"));
      reaktivieren.setIcon(VaadinIcon.ARROW_BACKWARD.create());
      reaktivieren.addThemeVariants(ButtonVariant.TERTIARY);
      reaktivieren.addClickListener(
          _ -> {
            StammdatenMessages.show(this, presenter.reaktivieren(lehrkraft));
            render();
          });
      Span text = new Span(getTranslation("stammdaten.lehrauftraege.lehrkraft-stillgelegt"));
      Div hint = new Div(text, reaktivieren);
      hint.addClassName("lehrauftraege__notice");
      section.add(hint);
    }

    List<FachRow> rows = presenter.rows(lehrkraft);
    List<FachRow> shown = new ArrayList<>(rows);
    opened.values().forEach(fach -> shown.add(new FachRow(fach.id(), fach.name(), List.of())));

    if (shown.isEmpty()) {
      Div empty = new Div();
      empty.addClassName("lehrauftraege__empty");
      empty.setText(getTranslation("stammdaten.lehrauftraege.empty"));
      section.add(empty);
    }
    boolean editable = !lehrkraft.stillgelegt();
    shown.forEach(row -> section.add(createRow(lehrkraft, row, editable)));

    if (editable) {
      section.add(createAddFach(lehrkraft, rows));
    }
    return section;
  }

  private Div createRow(LehrkraftItem lehrkraft, FachRow row, boolean editable) {
    Div line = new Div();
    line.addClassName("lehrauftraege__row");

    Span fach = new Span(row.fach());
    fach.addClassName("lehrauftraege__fach");

    Span klassen = new Span();
    klassen.addClassName("lehrauftraege__klassen");
    if (!row.hasKlassen()) {
      klassen.setText(getTranslation("stammdaten.lehrauftraege.none"));
      klassen.addClassName("lehrauftraege__klassen--none");
    }
    for (int i = 0; i < row.klassen().size(); i++) {
      KlasseEntry entry = row.klassen().get(i);
      Span name = new Span(entry.name() + (i < row.klassen().size() - 1 ? ", " : ""));
      if (entry.verdeckt() != Verdeckt.NONE) {
        name.addClassName("lehrauftraege__klasse--verdeckt");
      }
      klassen.add(name);
    }

    line.add(fach, klassen);
    if (editable) {
      line.add(createActions(lehrkraft, row));
    }
    createReason(row).ifPresent(line::add);
    if (editable && expanded.contains(row.fachId())) {
      line.add(createPicker(lehrkraft, row));
    }
    return line;
  }

  /** The reason why Lehraufträge of the line are not offered — in words, not only in grey. */
  private Optional<Component> createReason(FachRow row) {
    Set<String> reasons = new LinkedHashSet<>();
    List<String> hiddenKlassen = new ArrayList<>();
    for (KlasseEntry entry : row.klassen()) {
      switch (entry.verdeckt()) {
        case LEHRKRAFT -> reasons.add(getTranslation("stammdaten.lehrauftraege.verdeckt.lehrkraft"));
        case FACH -> reasons.add(getTranslation("stammdaten.lehrauftraege.verdeckt.fach"));
        case KLASSE -> hiddenKlassen.add(entry.name());
        case NONE -> {}
      }
    }
    if (!hiddenKlassen.isEmpty()) {
      reasons.add(
          getTranslation("stammdaten.lehrauftraege.verdeckt.klasse", String.join(", ", hiddenKlassen)));
    }
    if (reasons.isEmpty()) {
      return Optional.empty();
    }
    Div hint = new Div();
    hint.addClassName("lehrauftraege__reason");
    hint.setText(String.join(" ", reasons));
    return Optional.of(hint);
  }

  private Div createActions(LehrkraftItem lehrkraft, FachRow row) {
    Div actions = new Div();
    actions.addClassName("lehrauftraege__actions");

    Button add = new Button(getTranslation("stammdaten.lehrauftraege.add-klassen"));
    add.setIcon(VaadinIcon.PLUS.create());
    add.addThemeVariants(ButtonVariant.TERTIARY);
    add.addClickListener(
        _ -> {
          expanded.add(row.fachId());
          render();
        });
    actions.add(add);

    if (row.hasKlassen()) {
      Button stilllegen = new Button(getTranslation("stammdaten.lehrauftraege.stilllegen"));
      stilllegen.setIcon(VaadinIcon.ARCHIVE.create());
      stilllegen.addThemeVariants(ButtonVariant.TERTIARY);
      stilllegen.addClickListener(_ -> confirmStilllegen(row));
      actions.add(stilllegen);
    }
    return actions;
  }

  /** The Klassen selection under the line: the Fach is set, only the Klassen are chosen. */
  private Div createPicker(LehrkraftItem lehrkraft, FachRow row) {
    MultiSelectComboBox<KlasseItem> klassen = new MultiSelectComboBox<>();
    klassen.addClassName("lehrauftraege__picker-select");
    klassen.setLabel(getTranslation("stammdaten.lehrauftraege.picker.label", row.fach()));
    klassen.setItems(presenter.offeredKlassen(row));
    klassen.setItemLabelGenerator(KlasseItem::name);

    Button confirm = new Button(getTranslation("stammdaten.lehrauftraege.picker.confirm"));
    confirm.setIcon(VaadinIcon.CHECK.create());
    confirm.addThemeVariants(ButtonVariant.PRIMARY);
    confirm.setEnabled(false);
    klassen.addValueChangeListener(_ -> confirm.setEnabled(!klassen.getValue().isEmpty()));
    confirm.addClickListener(
        _ -> {
          List<UUID> ids = klassen.getValue().stream().map(KlasseItem::id).toList();
          Message message = presenter.erteilen(lehrkraft.id(), row.fachId(), ids, row.fach());
          StammdatenMessages.show(this, message);
          if (!message.error()) {
            close(row.fachId());
          }
          render();
        });

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"));
    abort.addThemeVariants(ButtonVariant.TERTIARY);
    abort.addClickListener(
        _ -> {
          close(row.fachId());
          render();
        });

    Div buttons = new Div(confirm, abort);
    buttons.addClassName("lehrauftraege__picker-buttons");
    Div picker = new Div(klassen, buttons);
    picker.addClassName("lehrauftraege__picker");
    return picker;
  }

  /** Closes the selection; a line that was only opened and got nothing disappears again. */
  private void close(UUID fachId) {
    expanded.remove(fachId);
    opened.remove(fachId);
  }

  private Div createAddFach(LehrkraftItem lehrkraft, List<FachRow> rows) {
    ComboBox<FachItem> select = new ComboBox<>();
    select.addClassName("lehrauftraege__add-fach");
    select.setPlaceholder(getTranslation("stammdaten.lehrauftraege.add-fach"));
    select.setAriaLabel(getTranslation("stammdaten.lehrauftraege.add-fach"));
    select.setPrefixComponent(VaadinIcon.PLUS.create());
    select.setItems(presenter.offeredFaecher(rows, opened.keySet()));
    select.setItemLabelGenerator(FachItem::name);
    select.addValueChangeListener(
        event -> {
          if (event.isFromClient() && event.getValue() != null) {
            opened.put(event.getValue().id(), event.getValue());
            expanded.add(event.getValue().id());
            render();
          }
        });
    Div row = new Div(select);
    row.addClassName("lehrauftraege__add");
    return row;
  }

  private void confirmStilllegen(FachRow row) {
    Map<UUID, String> klassen = new LinkedHashMap<>();
    row.klassen().forEach(entry -> klassen.put(entry.lehrauftragId(), entry.name()));
    new LehrauftraegeStilllegenDialog(
            getTranslation("stammdaten.lehrauftraege.stilllegen.title", row.fach()),
            klassen,
            ids -> {
              StammdatenMessages.show(this, presenter.stilllegenLehrauftraege(ids));
              render();
            })
        .open();
  }

  private Div fact(String labelKey, String value) {
    Span label = new Span(getTranslation(labelKey));
    label.addClassName("stammdaten-view__fact-label");
    Span text = new Span(value);
    text.addClassName("stammdaten-view__fact-value");
    Div fact = new Div(label, text);
    fact.addClassName("stammdaten-view__fact");
    return fact;
  }

  private void openChangeDialog(LehrkraftItem lehrkraft) {
    LehrkraftDialogs.change(
            this,
            lehrkraft,
            input -> {
              Message message =
                  presenter.change(
                      lehrkraft.id(), input.firstName(), input.lastName(), input.kuerzel());
              if (message.error()) {
                return new Refusal(message.text(this), message.key().endsWith("kuerzel"));
              }
              StammdatenMessages.show(this, message);
              render();
              return null;
            })
        .open();
  }

  private static Optional<UUID> parseId(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
