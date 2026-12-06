package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.prototype;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import jakarta.annotation.security.RolesAllowed;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * PROTOTYPE for #284 — throwaway, lives only on branch {@code prototype/284-stammdatenpflege-ui}.
 *
 * <p>Question: how does mass erteilen of Lehraufträge on the Lehrkraft page look, and is the
 * Schuljahreswechsel (stilllegen hundreds, then erteilen anew for ~80 Lehrkräfte) doable in
 * reasonable time? Three variants of the Lehrkraft page, switchable via {@code ?variant=A|B|C};
 * the tab "Alle Lehraufträge" is shared. Data is generated in memory per session (36 Klassen, 80
 * Lehrkräfte, 360 Lehraufträge); nothing touches the database. Texts are hard-coded on purpose.
 *
 * <p>Breaks ArchUnit rules on purpose (imports the Sprechtag layout); never merge.
 */
@Route(value = StammdatenPrototypeView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/prototype/stammdaten-prototype.css")
@CssImport("./styles/components/form-panel.css")
public class StammdatenPrototypeView extends Div implements BeforeEnterObserver {

  static final String ROUTE = "prototype/stammdaten";
  // Round 2: A won; A2–A4 try calmer arrangements of the same idea. B and C stay in the code
  // (round 1, commit 8ec3397) but are no longer in the switcher.
  private static final List<String> VARIANTS = List.of("A", "A2", "A3", "A4");
  private static final Map<String, String> VARIANT_NAMES =
      Map.of(
          "A", "Ausgangsfassung",
          "A2", "Zwei Panels wie im Sprechtag-Formular",
          "A3", "Je Fach eine Zeile, inline ergänzen",
          "A4", "Ruhige Liste, Erteilen im Dialog");

  private Data data;
  private String variant = "A";
  private Lk current;
  private int selectedTab;

  private final Div stateBar = new Div();
  private final Div lehrkraftTab = new Div();
  private final Div listTab = new Div();
  private final Div listRows = new Div();
  private final Span markedLabel = new Span();

  // List filters
  private String search = "";
  private Kl filterKlasse;
  private Fa filterFach;
  private boolean showStillgelegt;
  private final Set<La> marked = new HashSet<>();

  // Pending toggles for B and C: Fach -> Klassen that should be active afterwards
  private final Map<Fa, Set<Kl>> pending = new HashMap<>();
  private Fa rasterFach;
  private final Set<Fa> extraMatrixFaecher = new LinkedHashSet<>();

  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    variant =
        event
            .getLocation()
            .getQueryParameters()
            .getSingleParameter("variant")
            .filter(VARIANTS::contains)
            .orElse("A");
    data = Data.of(VaadinSession.getCurrent());
    if (current == null) {
      current = data.lehrkraefte.stream().filter(l -> !l.stillgelegt).findFirst().orElseThrow();
    }
    render();
  }

  // ---------------------------------------------------------------- frame

  private void render() {
    removeAll();
    addClassName("proto");

    Div header = new Div();
    header.addClassName("proto__header");
    Span eyebrow = new Span("Prototyp #284 – zum Wegwerfen");
    eyebrow.addClassName("proto__eyebrow");
    H2 title = new H2("Stammdaten");
    title.addClassName("proto__title");
    header.add(eyebrow, title);

    stateBar.addClassName("proto__state");

    TabSheet tabs = new TabSheet();
    tabs.addClassName("proto__tabs");
    tabs.add("Lehrkraft", lehrkraftTab);
    tabs.add("Alle Lehraufträge", listTab);
    tabs.setSelectedIndex(selectedTab);
    tabs.addSelectedChangeListener(e -> selectedTab = tabs.getSelectedIndex());

    add(header, stateBar, tabs, switcher());
    refreshAll();
  }

  private void refreshAll() {
    refreshState();
    renderLehrkraft();
    renderList();
  }

  private void tick() {
    data.actions++;
    refreshState();
  }

  private void refreshState() {
    stateBar.removeAll();
    long lkActive = data.lehrkraefte.stream().filter(l -> !l.stillgelegt).count();
    long laActive = data.auftraege.stream().filter(a -> !a.stillgelegt).count();
    long laCovered = data.auftraege.stream().filter(La::verdeckt).count();
    long laStill = data.auftraege.stream().filter(a -> a.stillgelegt).count();
    stateBar.add(
        stat("Lehrkräfte aktiv", lkActive),
        stat("Lehraufträge aktiv", laActive),
        stat("davon verdeckt", laCovered),
        stat("stillgelegt", laStill),
        stat("Aktionen bisher", data.actions));
    Button reset = new Button("Daten zurücksetzen");
    reset.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
    reset.addClickListener(
        e -> {
          data = Data.reset(VaadinSession.getCurrent());
          current = data.lehrkraefte.get(0);
          marked.clear();
          resetPending();
          refreshAll();
        });
    stateBar.add(reset);
  }

  private static Component stat(String label, long value) {
    Div stat = new Div();
    stat.addClassName("proto__stat");
    Span v = new Span(String.valueOf(value));
    v.addClassName("proto__stat-value");
    Span l = new Span(label);
    l.addClassName("proto__stat-label");
    stat.add(v, l);
    return stat;
  }

  private Component switcher() {
    Div bar = new Div();
    bar.addClassName("proto-switcher");
    int i = VARIANTS.indexOf(variant);
    String prev = VARIANTS.get((i + VARIANTS.size() - 1) % VARIANTS.size());
    String next = VARIANTS.get((i + 1) % VARIANTS.size());
    Button left = new Button("←", e -> go(prev));
    left.setId("proto-prev");
    Button right = new Button("→", e -> go(next));
    right.setId("proto-next");
    Span label = new Span(variant + " (" + VARIANT_NAMES.get(variant) + ")");
    label.addClassName("proto-switcher__label");
    bar.add(left, label, right);
    bar.getElement()
        .executeJs(
            """
            if (!window.__protoKeys) {
              window.__protoKeys = true;
              document.addEventListener('keydown', e => {
                const t = e.composedPath()[0];
                if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.isContentEditable)) return;
                if (e.key === 'ArrowLeft') document.getElementById('proto-prev')?.click();
                if (e.key === 'ArrowRight') document.getElementById('proto-next')?.click();
              });
            }
            """);
    return bar;
  }

  private void go(String target) {
    getUI().ifPresent(ui -> ui.navigate(ROUTE, QueryParameters.of("variant", target)));
  }

  // ---------------------------------------------------------------- Lehrkraft tab

  private void renderLehrkraft() {
    lehrkraftTab.removeAll();
    lehrkraftTab.addClassName("proto-lk");

    Div picker = new Div();
    picker.addClassName("proto-lk__picker");
    ComboBox<Lk> combo = new ComboBox<>("Lehrkraft");
    combo.addClassName("proto-lk__combo");
    combo.setItems(data.lehrkraefte);
    combo.setItemLabelGenerator(Lk::label);
    combo.setValue(current);
    combo.addValueChangeListener(
        e -> {
          if (e.isFromClient() && e.getValue() != null) {
            selectLehrkraft(e.getValue());
          }
        });
    Button prev = new Button("Vorige Lehrkraft", VaadinIcon.ARROW_LEFT.create(), e -> step(-1));
    Button next = new Button("Nächste Lehrkraft", VaadinIcon.ARROW_RIGHT.create(), e -> step(1));
    next.setIconAfterText(true);
    prev.addThemeVariants(ButtonVariant.TERTIARY);
    next.addThemeVariants(ButtonVariant.TERTIARY);
    Div nav = new Div();
    nav.addClassName("proto-lk__nav");
    nav.add(prev, next);
    picker.add(combo, nav);
    lehrkraftTab.add(picker);

    if (current.stillgelegt) {
      Div hint = new Div();
      hint.addClassName("proto__hint");
      hint.setText(
          "Diese Lehrkraft ist stillgelegt. Ihre Lehraufträge sind verdeckt und werden nicht"
              + " angeboten. Reaktivieren bringt sie mit allen Lehraufträgen zurück.");
      Button reakt = new Button("Lehrkraft reaktivieren");
      reakt.addClickListener(
          e -> {
            current.stillgelegt = false;
            tick();
            refreshAll();
          });
      hint.add(reakt);
      lehrkraftTab.add(hint);
    }

    switch (variant) {
      case "A2" -> lehrkraftTab.add(variantA2());
      case "A3" -> lehrkraftTab.add(variantA3());
      case "A4" -> lehrkraftTab.add(variantA4());
      default -> lehrkraftTab.add(variantA());
    }
  }

  // ---- Round 2, shared: Fach rows with Klassen as plain text, stilllegen per Fach in a dialog

  private Map<Fa, List<La>> activeByFach(Lk lk) {
    return data.auftraege.stream()
        .filter(a -> a.lk == lk && !a.stillgelegt)
        .sorted(Comparator.comparing((La a) -> a.kl.order()))
        .collect(
            Collectors.groupingBy(
                a -> a.fa,
                () -> new java.util.TreeMap<>(Comparator.comparing((Fa f) -> f.name)),
                Collectors.toList()));
  }

  private Div fachRow(Fa fa, List<La> las, Component... actions) {
    Div row = new Div();
    row.addClassName("proto-fachrow");
    Span name = new Span(fa.name);
    name.addClassName("proto-fachrow__fach");
    Span klassen =
        new Span(
            las.isEmpty()
                ? "–"
                : las.stream().map(a -> a.kl.name).collect(Collectors.joining(", ")));
    klassen.addClassName("proto-fachrow__klassen");
    if (las.stream().anyMatch(La::verdeckt)) {
      klassen.addClassName("proto-fachrow__klassen--verdeckt");
      klassen.getElement().setAttribute("title", "verdeckt: " + las.get(0).coverReason());
    }
    Div acts = new Div();
    acts.addClassName("proto-fachrow__actions");
    acts.add(actions);
    row.add(name, klassen, acts);
    return row;
  }

  private Button stilllegenButton(Fa fa) {
    Button b = new Button("Lehrauftrag stilllegen", VaadinIcon.ARCHIVE.create(), e -> stilllegenDialog(fa));
    b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
    return b;
  }

  private void stilllegenDialog(Fa fa) {
    tick();
    List<La> las = activeByFach(current).getOrDefault(fa, List.of());
    Dialog dialog = new Dialog();
    dialog.addClassName("proto-dialog");
    dialog.setHeaderTitle(fa.name + " – Lehraufträge stilllegen");
    CheckboxGroup<La> group = new CheckboxGroup<>("In welchen Klassen?");
    group.setItems(las);
    group.setItemLabelGenerator(a -> a.kl.name);
    group.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);
    dialog.add(
        group,
        new Paragraph(
            "Bestehende Buchungen bleiben bestehen. Freie Termine sind in laufenden Sprechtagen"
                + " nicht mehr buchbar."));
    Button cancel = new Button("Abbrechen", e -> dialog.close());
    cancel.addThemeVariants(ButtonVariant.TERTIARY);
    Button ok = new Button("Stilllegen");
    ok.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    ok.setEnabled(false);
    group.addValueChangeListener(
        e -> {
          tick();
          ok.setEnabled(!e.getValue().isEmpty());
          ok.setText(e.getValue().isEmpty() ? "Stilllegen" : e.getValue().size() + " stilllegen");
        });
    ok.addClickListener(
        e -> {
          group.getValue().forEach(a -> a.stillgelegt = true);
          dialog.close();
          tick();
          refreshAll();
        });
    dialog.getFooter().add(cancel, ok);
    dialog.open();
  }

  private void erteilenAndReport(Fa fa, Set<Kl> klassen) {
    int[] r = data.erteilen(current, fa, klassen);
    Notification.show(
        r[0] + " neu erteilt" + (r[1] > 0 ? ", " + r[1] + " waren schon vorhanden" : "") + ".");
    tick();
    refreshAll();
  }

  private MultiSelectComboBox<Kl> klassenField(String label, Fa fa) {
    MultiSelectComboBox<Kl> klassen = new MultiSelectComboBox<>(label);
    Set<Kl> already = fa == null ? Set.of() : activeKlassenOf(current, fa);
    klassen.setItems(activeKlassen().stream().filter(k -> !already.contains(k)).toList());
    klassen.setItemLabelGenerator(k -> k.name);
    klassen.setPlaceholder("Klassen wählen");
    klassen.addSelectionListener(e -> tick());
    return klassen;
  }

  // ---- A2: two form panels like the Sprechtag form

  private Component variantA2() {
    Div root = new Div();
    root.addClassName("proto-a2");

    Div table = new Div();
    table.addClassName("proto-fachtable");
    Map<Fa, List<La>> byFach = activeByFach(current);
    if (byFach.isEmpty()) {
      table.add(new Span("Noch keine Lehraufträge."));
    }
    byFach.forEach((fa, las) -> table.add(fachRow(fa, las, stilllegenButton(fa))));

    Div form = new Div();
    form.addClassName("proto-a2__form");
    Select<Fa> fach = new Select<>();
    fach.setLabel("Fach");
    fach.setPlaceholder("Fach wählen");
    fach.setItems(activeFaecher());
    fach.setItemLabelGenerator(f -> f == null ? "" : f.name);
    MultiSelectComboBox<Kl> klassen = klassenField("Klassen", null);
    fach.addValueChangeListener(
        e -> {
          tick();
          Set<Kl> already = e.getValue() == null ? Set.of() : activeKlassenOf(current, e.getValue());
          klassen.setItems(activeKlassen().stream().filter(k -> !already.contains(k)).toList());
        });
    Div actions = new Div();
    actions.addClassName("proto-a2__actions");
    Button erteilen = new Button("Erteilen");
    erteilen.addThemeVariants(ButtonVariant.PRIMARY);
    erteilen.addClickListener(
        e -> {
          if (fach.getValue() == null || klassen.getSelectedItems().isEmpty()) {
            Notification.show("Fach und mindestens eine Klasse wählen.");
            return;
          }
          erteilenAndReport(fach.getValue(), klassen.getSelectedItems());
        });
    actions.add(erteilen);
    form.add(fach, klassen, actions);

    root.add(
        formPanel(
            "Unterricht",
            "Was " + current.name() + " in welcher Klasse unterrichtet.",
            table),
        formPanel(
            "Lehraufträge erteilen",
            "Ein Fach, beliebig viele Klassen. Bereits erteilte stehen nicht zur Wahl.",
            form));
    return root;
  }

  private static Div formPanel(String title, String description, Component content) {
    Div panel = new Div();
    panel.addClassName("form-panel");
    panel.addClassName("proto-panel");
    Div label = new Div();
    Div t = new Div();
    t.setText(title);
    t.addClassName("form-panel__title");
    Div d = new Div();
    d.setText(description);
    d.addClassName("form-panel__description");
    label.add(t, d);
    Div form = new Div();
    form.addClassName("form-panel__form");
    form.add(content);
    panel.add(label, form);
    return panel;
  }

  // ---- A3: one row per Fach, Klassen added inline in that row

  private Fa expandedFach;

  private Component variantA3() {
    Div root = new Div();
    root.addClassName("proto-a3");
    H3 h = new H3("Unterricht von " + current.name());
    h.addClassName("proto__section-title");
    root.add(h);

    Div table = new Div();
    table.addClassName("proto-fachtable");
    Map<Fa, List<La>> byFach = new java.util.TreeMap<>(Comparator.comparing((Fa f) -> f.name));
    byFach.putAll(activeByFach(current));
    if (expandedFach != null) {
      byFach.putIfAbsent(expandedFach, List.of());
    }
    byFach.forEach(
        (fa, las) -> {
          Button add = new Button("Klassen hinzufügen", VaadinIcon.PLUS.create());
          add.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
          add.addClickListener(
              e -> {
                expandedFach = fa;
                tick();
                renderLehrkraft();
              });
          table.add(
              las.isEmpty() ? fachRow(fa, las, add) : fachRow(fa, las, add, stilllegenButton(fa)));
          if (fa == expandedFach) {
            Div editor = new Div();
            editor.addClassName("proto-fachrow__editor");
            MultiSelectComboBox<Kl> klassen = klassenField(null, fa);
            klassen.getElement().setAttribute("aria-label", "Klassen für " + fa.name);
            Button ok = new Button("Hinzufügen", VaadinIcon.CHECK.create());
            ok.addThemeVariants(ButtonVariant.PRIMARY);
            ok.addClickListener(
                e -> {
                  if (klassen.getSelectedItems().isEmpty()) {
                    return;
                  }
                  expandedFach = null;
                  erteilenAndReport(fa, klassen.getSelectedItems());
                });
            Button cancel = new Button("Abbrechen");
            cancel.addThemeVariants(ButtonVariant.TERTIARY);
            cancel.addClickListener(
                e -> {
                  expandedFach = null;
                  tick();
                  renderLehrkraft();
                });
            editor.add(klassen, ok, cancel);
            table.add(editor);
            klassen.focus();
          }
        });
    root.add(table);

    Select<Fa> other = new Select<>();
    other.setPlaceholder("Fach hinzufügen");
    other.setPrefixComponent(VaadinIcon.PLUS.create());
    other.addClassName("proto-a3__more");
    other.setItems(activeFaecher().stream().filter(f -> !byFach.containsKey(f)).toList());
    other.setItemLabelGenerator(f -> f == null ? "" : f.name);
    other.addValueChangeListener(
        e -> {
          if (e.isFromClient() && e.getValue() != null) {
            expandedFach = e.getValue();
            tick();
            renderLehrkraft();
          }
        });
    root.add(other);
    return root;
  }

  // ---- A4: calm list, erteilen in a dialog with Klassen grouped by Jahrgang

  private Component variantA4() {
    Div root = new Div();
    root.addClassName("proto-a4");
    Div head = new Div();
    head.addClassName("proto-a4__head");
    H3 h = new H3("Unterricht von " + current.name());
    h.addClassName("proto__section-title");
    Button erteilen = new Button("Lehraufträge erteilen", e -> erteilenDialog());
    erteilen.addThemeVariants(ButtonVariant.PRIMARY);
    head.add(h, erteilen);
    root.add(head);

    Div table = new Div();
    table.addClassName("proto-fachtable");
    Map<Fa, List<La>> byFach = activeByFach(current);
    if (byFach.isEmpty()) {
      table.add(new Span("Noch keine Lehraufträge."));
    }
    byFach.forEach((fa, las) -> table.add(fachRow(fa, las, stilllegenButton(fa))));
    root.add(table);
    return root;
  }

  private void erteilenDialog() {
    tick();
    Dialog dialog = new Dialog();
    dialog.addClassName("proto-dialog");
    dialog.addClassName("proto-dialog--wide");
    dialog.setHeaderTitle("Lehraufträge erteilen – " + current.name());
    Select<Fa> fach = new Select<>();
    fach.setLabel("Fach");
    fach.setPlaceholder("Fach wählen");
    fach.setItems(activeFaecher());
    fach.setItemLabelGenerator(f -> f == null ? "" : f.name);
    fach.setWidthFull();

    Div groups = new Div();
    groups.addClassName("proto-jahrgaenge");
    List<CheckboxGroup<Kl>> all = new ArrayList<>();
    Button ok = new Button("Erteilen");
    ok.addThemeVariants(ButtonVariant.PRIMARY);
    ok.setEnabled(false);
    Runnable updateOk =
        () -> {
          long n =
              all.stream()
                  .flatMap(g -> g.getValue().stream())
                  .filter(k -> fach.getValue() == null || !activeKlassenOf(current, fach.getValue()).contains(k))
                  .count();
          ok.setEnabled(fach.getValue() != null && n > 0);
          ok.setText(n == 0 ? "Erteilen" : n + " erteilen");
        };
    klassenByJahrgang()
        .forEach(
            (jg, ks) -> {
              CheckboxGroup<Kl> g = new CheckboxGroup<>("Jahrgang " + jg);
              g.setItems(ks);
              g.setItemLabelGenerator(k -> k.name);
              g.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);
              g.addValueChangeListener(
                  e -> {
                    if (e.isFromClient()) {
                      tick();
                    }
                    updateOk.run();
                  });
              all.add(g);
              groups.add(g);
            });
    fach.addValueChangeListener(
        e -> {
          tick();
          Set<Kl> already = e.getValue() == null ? Set.of() : activeKlassenOf(current, e.getValue());
          for (CheckboxGroup<Kl> g : all) {
            // Already erteilte Klassen show as ticked and locked; a Fach switch starts afresh.
            g.setItemEnabledProvider(k -> !already.contains(k));
            g.setValue(
                g.getListDataView().getItems().filter(already::contains).collect(Collectors.toSet()));
          }
          updateOk.run();
        });
    ok.addClickListener(
        e -> {
          Set<Kl> chosen = new HashSet<>();
          all.forEach(g -> chosen.addAll(g.getValue()));
          chosen.removeAll(activeKlassenOf(current, fach.getValue()));
          dialog.close();
          erteilenAndReport(fach.getValue(), chosen);
        });
    Button cancel = new Button("Abbrechen", e -> dialog.close());
    cancel.addThemeVariants(ButtonVariant.TERTIARY);
    dialog.add(fach, groups);
    dialog.getFooter().add(cancel, ok);
    dialog.open();
  }

  private void step(int delta) {
    int i = data.lehrkraefte.indexOf(current);
    int n = data.lehrkraefte.size();
    selectLehrkraft(data.lehrkraefte.get((i + delta + n) % n));
  }

  private void selectLehrkraft(Lk lk) {
    current = lk;
    resetPending();
    tick();
    renderLehrkraft();
  }

  private void resetPending() {
    expandedFach = null;
    pending.clear();
    extraMatrixFaecher.clear();
    rasterFach = null;
  }

  // ---- Variant A: grouped chips + form with multi-select

  private Component variantA() {
    Div root = new Div();
    root.addClassName("proto-a");

    H3 h = new H3("Lehraufträge von " + current.name());
    h.addClassName("proto__section-title");
    root.add(h);

    Map<Fa, List<La>> byFach =
        data.auftraege.stream()
            .filter(a -> a.lk == current && !a.stillgelegt)
            .sorted(Comparator.comparing((La a) -> a.kl.order()))
            .collect(
                Collectors.groupingBy(
                    a -> a.fa,
                    () -> new java.util.TreeMap<>(Comparator.comparing((Fa f) -> f.name)),
                    Collectors.toList()));

    if (byFach.isEmpty()) {
      root.add(new Paragraph("Noch keine aktiven Lehraufträge."));
    }
    for (Map.Entry<Fa, List<La>> entry : byFach.entrySet()) {
      Div row = new Div();
      row.addClassName("proto-a__row");
      Span fach = new Span(entry.getKey().name);
      fach.addClassName("proto-a__fach");
      Div chips = new Div();
      chips.addClassName("proto-a__chips");
      for (La la : entry.getValue()) {
        Span chip = new Span(la.kl.name);
        chip.addClassName("proto-chip");
        if (la.verdeckt()) {
          chip.addClassName("proto-chip--verdeckt");
          chip.getElement().setAttribute("title", "verdeckt: " + la.coverReason());
        }
        Button x = new Button("×");
        x.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        x.addClassName("proto-chip__remove");
        x.getElement().setAttribute("aria-label", "Lehrauftrag stilllegen");
        x.addClickListener(
            e ->
                confirmStilllegen(
                    List.of(la),
                    () -> {
                      la.stillgelegt = true;
                      refreshAll();
                    }));
        chip.add(x);
        chips.add(chip);
      }
      row.add(fach, chips);
      root.add(row);
    }

    H3 add = new H3("Lehraufträge erteilen");
    add.addClassName("proto__section-title");
    Div form = new Div();
    form.addClassName("proto-a__form");
    Select<Fa> fach = new Select<>();
    fach.setLabel("Fach");
    fach.setItems(activeFaecher());
    fach.setItemLabelGenerator(f -> f == null ? "" : f.name);
    MultiSelectComboBox<Kl> klassen = new MultiSelectComboBox<>("Klassen");
    klassen.addClassName("proto-a__klassen");
    klassen.setItems(activeKlassen());
    klassen.setItemLabelGenerator(k -> k.name);
    klassen.addSelectionListener(e -> tick());
    fach.addValueChangeListener(e -> tick());
    Button erteilen = new Button("Erteilen");
    erteilen.addThemeVariants(ButtonVariant.PRIMARY);
    erteilen.addClickListener(
        e -> {
          if (fach.getValue() == null || klassen.getSelectedItems().isEmpty()) {
            Notification.show("Fach und mindestens eine Klasse wählen.");
            return;
          }
          int[] r = data.erteilen(current, fach.getValue(), klassen.getSelectedItems());
          Notification.show(r[0] + " neu erteilt, " + r[1] + " waren schon vorhanden.");
          tick();
          refreshAll();
        });
    form.add(fach, klassen, erteilen);
    root.add(add, form);
    return root;
  }

  // ---- Variant B: one Fach at a time, Jahrgang raster with toggles

  private Component variantB() {
    Div root = new Div();
    root.addClassName("proto-b");

    List<Fa> own = faecherOf(current);
    if (rasterFach == null) {
      rasterFach = own.isEmpty() ? activeFaecher().get(0) : own.get(0);
    }

    Div fachBar = new Div();
    fachBar.addClassName("proto-b__faecher");
    for (Fa f : own) {
      Button b = new Button(f.name + " (" + activeCount(current, f) + ")");
      b.addThemeVariants(f == rasterFach ? ButtonVariant.PRIMARY : ButtonVariant.TERTIARY);
      b.addClickListener(
          e -> {
            rasterFach = f;
            tick();
            renderLehrkraft();
          });
      fachBar.add(b);
    }
    Select<Fa> other = new Select<>();
    other.setPlaceholder("anderes Fach …");
    other.setItems(activeFaecher().stream().filter(f -> !own.contains(f)).toList());
    other.setItemLabelGenerator(f -> f == null ? "" : f.name);
    other.addValueChangeListener(
        e -> {
          if (e.isFromClient() && e.getValue() != null) {
            rasterFach = e.getValue();
            tick();
            renderLehrkraft();
          }
        });
    fachBar.add(other);
    root.add(fachBar);

    H3 h = new H3(rasterFach.name + " – in welchen Klassen?");
    h.addClassName("proto__section-title");
    root.add(h);

    Set<Kl> target = pendingFor(rasterFach);
    Div raster = new Div();
    raster.addClassName("proto-b__raster");
    Map<Integer, List<Kl>> byJahrgang = klassenByJahrgang();
    for (Map.Entry<Integer, List<Kl>> jg : byJahrgang.entrySet()) {
      Div row = new Div();
      row.addClassName("proto-b__row");
      List<Kl> ks = jg.getValue();
      boolean all = target.containsAll(ks);
      Button label = new Button("Jg. " + jg.getKey());
      label.addClassName("proto-b__jg");
      label.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
      label.getElement().setAttribute("title", all ? "ganzen Jahrgang abwählen" : "ganzen Jahrgang wählen");
      label.addClickListener(
          e -> {
            if (all) {
              ks.forEach(target::remove);
            } else {
              target.addAll(ks);
            }
            tick();
            renderLehrkraft();
          });
      row.add(label);
      for (Kl k : ks) {
        row.add(toggleCell(rasterFach, k, target, k.name.substring(k.name.length() - 1)));
      }
      raster.add(row);
    }
    root.add(raster, legend(), pendingFooter());
    return root;
  }

  // ---- Variant C: matrix of all Fächer of the Lehrkraft × all Klassen

  private Component variantC() {
    Div root = new Div();
    root.addClassName("proto-c");

    List<Fa> rows = new ArrayList<>(faecherOf(current));
    extraMatrixFaecher.stream().filter(f -> !rows.contains(f)).forEach(rows::add);

    Div scroller = new Div();
    scroller.addClassName("proto-c__scroller");
    Div table = new Div();
    table.addClassName("proto-c__table");

    Map<Integer, List<Kl>> byJahrgang = klassenByJahrgang();
    Div head = new Div();
    head.addClassName("proto-c__row");
    head.addClassName("proto-c__row--head");
    Span corner = new Span("Fach");
    corner.addClassName("proto-c__fach");
    head.add(corner);
    for (Map.Entry<Integer, List<Kl>> jg : byJahrgang.entrySet()) {
      Div group = new Div();
      group.addClassName("proto-c__group");
      Span gl = new Span(String.valueOf(jg.getKey()));
      gl.addClassName("proto-c__group-label");
      Div letters = new Div();
      letters.addClassName("proto-c__letters");
      for (Kl k : jg.getValue()) {
        letters.add(new Span(k.name.substring(k.name.length() - 1)));
      }
      group.add(gl, letters);
      head.add(group);
    }
    table.add(head);

    for (Fa f : rows) {
      Set<Kl> target = pendingFor(f);
      Div row = new Div();
      row.addClassName("proto-c__row");
      Span name = new Span(f.kuerzel);
      name.addClassName("proto-c__fach");
      name.getElement().setAttribute("title", f.name);
      row.add(name);
      for (Map.Entry<Integer, List<Kl>> jg : byJahrgang.entrySet()) {
        Div group = new Div();
        group.addClassName("proto-c__group");
        group.addClassName("proto-c__group--cells");
        for (Kl k : jg.getValue()) {
          group.add(toggleCell(f, k, target, ""));
        }
        row.add(group);
      }
      table.add(row);
    }
    scroller.add(table);

    Select<Fa> add = new Select<>();
    add.setPlaceholder("Fach hinzufügen …");
    add.setItems(activeFaecher().stream().filter(f -> !rows.contains(f)).toList());
    add.setItemLabelGenerator(f -> f == null ? "" : f.name);
    add.addValueChangeListener(
        e -> {
          if (e.isFromClient() && e.getValue() != null) {
            extraMatrixFaecher.add(e.getValue());
            tick();
            renderLehrkraft();
          }
        });

    H3 h = new H3("Unterrichtsverteilung von " + current.name());
    h.addClassName("proto__section-title");
    root.add(h, scroller, add, legend(), pendingFooter());
    return root;
  }

  // ---- shared bits for B and C

  private Set<Kl> pendingFor(Fa f) {
    return pending.computeIfAbsent(f, x -> new HashSet<>(activeKlassenOf(current, f)));
  }

  private Button toggleCell(Fa f, Kl k, Set<Kl> target, String text) {
    boolean active = activeKlassenOf(current, f).contains(k);
    boolean on = target.contains(k);
    boolean vorjahr = !active && data.hasStillgelegt(current, k, f);
    Button cell = new Button(text);
    cell.addClassName("proto-cell");
    cell.addClassName(on ? "proto-cell--on" : "proto-cell--off");
    if (on != active) {
      cell.addClassName(on ? "proto-cell--add" : "proto-cell--remove");
    }
    if (vorjahr && !on) {
      cell.addClassName("proto-cell--vorjahr");
    }
    cell.getElement().setAttribute("title", f.name + " in " + k.name);
    cell.addClickListener(
        e -> {
          if (!target.remove(k)) {
            target.add(k);
          }
          tick();
          renderLehrkraft();
        });
    return cell;
  }

  private Component legend() {
    Div legend = new Div();
    legend.addClassName("proto-legend");
    legend.add(
        legendItem("proto-cell--on", "erteilt"),
        legendItem("proto-cell--on proto-cell--add", "wird erteilt"),
        legendItem("proto-cell--off proto-cell--remove", "wird stillgelegt"),
        legendItem("proto-cell--off proto-cell--vorjahr", "war erteilt (stillgelegt)"));
    return legend;
  }

  private static Component legendItem(String classes, String text) {
    Span item = new Span();
    item.addClassName("proto-legend__item");
    Span swatch = new Span();
    swatch.addClassName("proto-cell");
    for (String c : classes.split(" ")) {
      swatch.addClassName(c);
    }
    swatch.addClassName("proto-cell--swatch");
    item.add(swatch, new Span(text));
    return item;
  }

  private Component pendingFooter() {
    int add = 0;
    List<La> remove = new ArrayList<>();
    for (Map.Entry<Fa, Set<Kl>> e : pending.entrySet()) {
      Set<Kl> active = activeKlassenOf(current, e.getKey());
      for (Kl k : e.getValue()) {
        if (!active.contains(k)) {
          add++;
        }
      }
      for (Kl k : active) {
        if (!e.getValue().contains(k)) {
          data.active(current, k, e.getKey()).ifPresent(remove::add);
        }
      }
    }
    Div footer = new Div();
    footer.addClassName("proto-footer");
    Span summary =
        new Span(
            add == 0 && remove.isEmpty()
                ? "Keine Änderungen"
                : "Änderungen: " + add + " erteilen, " + remove.size() + " stilllegen");
    Button discard = new Button("Verwerfen");
    discard.addThemeVariants(ButtonVariant.TERTIARY);
    discard.setEnabled(add > 0 || !remove.isEmpty());
    discard.addClickListener(
        e -> {
          resetPending();
          tick();
          renderLehrkraft();
        });
    Button apply = new Button("Übernehmen");
    apply.addThemeVariants(ButtonVariant.PRIMARY);
    apply.setEnabled(add > 0 || !remove.isEmpty());
    apply.addClickListener(
        e -> {
          Runnable doApply =
              () -> {
                for (Map.Entry<Fa, Set<Kl>> p : pending.entrySet()) {
                  data.erteilen(current, p.getKey(), p.getValue());
                }
                remove.forEach(la -> la.stillgelegt = true);
                resetPending();
                refreshAll();
              };
          if (remove.isEmpty()) {
            tick();
            doApply.run();
          } else {
            confirmStilllegen(remove, doApply);
          }
        });
    footer.add(summary, discard, apply);
    return footer;
  }

  // ---------------------------------------------------------------- list tab

  private void renderList() {
    listTab.removeAll();
    listTab.addClassName("proto-list");

    Div filters = new Div();
    filters.addClassName("proto-list__filters");
    TextField searchField = new TextField();
    searchField.setPlaceholder("Suchen: Kürzel, Name, Klasse, Fach");
    searchField.setValue(search);
    searchField.setValueChangeMode(ValueChangeMode.LAZY);
    searchField.setClearButtonVisible(true);
    searchField.addValueChangeListener(
        e -> {
          search = e.getValue().trim().toLowerCase();
          tick();
          renderRows();
        });
    Select<Kl> klasse = new Select<>();
    klasse.setEmptySelectionAllowed(true);
    klasse.setEmptySelectionCaption("Alle Klassen");
    klasse.setItems(data.klassen);
    klasse.setItemLabelGenerator(k -> k == null ? "Alle Klassen" : k.name);
    klasse.setValue(filterKlasse);
    klasse.addValueChangeListener(
        e -> {
          filterKlasse = e.getValue();
          tick();
          renderRows();
        });
    Select<Fa> fach = new Select<>();
    fach.setEmptySelectionAllowed(true);
    fach.setEmptySelectionCaption("Alle Fächer");
    fach.setItems(data.faecher);
    fach.setItemLabelGenerator(f -> f == null ? "Alle Fächer" : f.name);
    fach.setValue(filterFach);
    fach.addValueChangeListener(
        e -> {
          filterFach = e.getValue();
          tick();
          renderRows();
        });
    Checkbox still = new Checkbox("Auch stillgelegte zeigen", showStillgelegt);
    still.addValueChangeListener(
        e -> {
          showStillgelegt = e.getValue();
          tick();
          renderRows();
        });
    filters.add(searchField, klasse, fach, still);

    Div actions = new Div();
    actions.addClassName("proto-list__actions");
    Checkbox all = new Checkbox("Alle angezeigten markieren");
    all.addValueChangeListener(
        e -> {
          if (!e.isFromClient()) {
            return;
          }
          if (e.getValue()) {
            marked.addAll(filtered());
          } else {
            marked.removeAll(filtered());
          }
          tick();
          renderRows();
        });
    Button stilllegen = new Button("Markierte stilllegen");
    stilllegen.addThemeVariants(ButtonVariant.ERROR);
    stilllegen.addClickListener(
        e -> {
          List<La> targets = marked.stream().filter(a -> !a.stillgelegt).toList();
          if (targets.isEmpty()) {
            Notification.show("Keine aktiven Lehraufträge markiert.");
            return;
          }
          confirmStilllegen(
              targets,
              () -> {
                targets.forEach(a -> a.stillgelegt = true);
                marked.clear();
                refreshAll();
              });
        });
    Button reakt = new Button("Markierte reaktivieren");
    reakt.addClickListener(
        e -> {
          int ok = 0;
          int conflict = 0;
          for (La a : marked) {
            if (!a.stillgelegt) {
              continue;
            }
            if (a.lk.stillgelegt
                || a.kl.stillgelegt
                || a.fa.stillgelegt
                || data.active(a.lk, a.kl, a.fa).isPresent()) {
              conflict++;
            } else {
              a.stillgelegt = false;
              ok++;
            }
          }
          Notification.show(
              ok
                  + " reaktiviert"
                  + (conflict > 0
                      ? ", " + conflict + " nicht – Bezug stillgelegt oder Tripel schon aktiv"
                      : ""));
          marked.clear();
          tick();
          refreshAll();
        });
    markedLabel.addClassName("proto-list__marked");
    actions.add(all, markedLabel, stilllegen, reakt);

    listRows.addClassName("proto-table");
    listTab.add(filters, actions, listRows);
    renderRows();
  }

  private List<La> filtered() {
    return data.auftraege.stream()
        .filter(a -> showStillgelegt || !a.stillgelegt)
        .filter(a -> filterKlasse == null || a.kl == filterKlasse)
        .filter(a -> filterFach == null || a.fa == filterFach)
        .filter(
            a ->
                search.isEmpty()
                    || (a.lk.label() + " " + a.kl.name + " " + a.fa.name + " " + a.fa.kuerzel)
                        .toLowerCase()
                        .contains(search))
        .sorted(
            Comparator.comparing((La a) -> a.kl.order())
                .thenComparing(a -> a.fa.name)
                .thenComparing(a -> a.lk.kuerzel))
        .toList();
  }

  private void renderRows() {
    listRows.removeAll();
    List<La> rows = filtered();
    markedLabel.setText(marked.size() + " markiert · " + rows.size() + " angezeigt");

    Div head = new Div();
    head.addClassName("proto-table__row");
    head.addClassName("proto-table__row--head");
    head.add(new Span(""), new Span("Klasse"), new Span("Fach"), new Span("Lehrkraft"), new Span("Status"));
    listRows.add(head);

    for (La a : rows) {
      Div row = new Div();
      row.addClassName("proto-table__row");
      if (a.stillgelegt) {
        row.addClassName("proto-table__row--stillgelegt");
      }
      Checkbox mark = new Checkbox(marked.contains(a));
      mark.addValueChangeListener(
          e -> {
            if (e.getValue()) {
              marked.add(a);
            } else {
              marked.remove(a);
            }
            tick();
            markedLabel.setText(marked.size() + " markiert · " + rows.size() + " angezeigt");
          });
      Span klasse = new Span(a.kl.name);
      klasse.addClassName("proto-table__anchor");
      Span status = new Span(a.stillgelegt ? "stillgelegt" : a.verdeckt() ? "verdeckt" : "aktiv");
      status.addClassName("proto-badge");
      status.addClassName(
          "proto-badge--" + (a.stillgelegt ? "still" : a.verdeckt() ? "verdeckt" : "aktiv"));
      if (a.verdeckt()) {
        status.setText("verdeckt – " + a.coverReason());
      }
      row.add(mark, klasse, new Span(a.fa.name), new Span(a.lk.label()), status);
      listRows.add(row);
    }
  }

  // ---------------------------------------------------------------- confirm

  private void confirmStilllegen(List<La> targets, Runnable action) {
    Dialog dialog = new Dialog();
    dialog.addClassName("proto-dialog");
    dialog.setHeaderTitle(
        targets.size() == 1
            ? "Lehrauftrag stilllegen?"
            : targets.size() + " Lehraufträge stilllegen?");
    if (targets.size() == 1) {
      La la = targets.get(0);
      dialog.add(new Paragraph(la.fa.name + " in der " + la.kl.name + " – " + la.lk.name()));
    }
    dialog.add(
        new Paragraph(
            "Bestehende Buchungen bleiben bestehen. Freie Termine sind in laufenden Sprechtagen"
                + " nicht mehr buchbar. Stillgelegtes lässt sich über „Auch stillgelegte zeigen“"
                + " wieder reaktivieren."));
    Button cancel = new Button("Abbrechen", e -> dialog.close());
    cancel.addThemeVariants(ButtonVariant.TERTIARY);
    Button ok =
        new Button(
            "Stilllegen",
            e -> {
              dialog.close();
              tick();
              action.run();
            });
    ok.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    dialog.getFooter().add(cancel, ok);
    dialog.open();
    tick();
  }

  // ---------------------------------------------------------------- queries on the stub data

  private List<Fa> activeFaecher() {
    return data.faecher.stream().filter(f -> !f.stillgelegt).toList();
  }

  private List<Kl> activeKlassen() {
    return data.klassen.stream().filter(k -> !k.stillgelegt).toList();
  }

  /** Fächer the Lehrkraft has or had a Lehrauftrag in, by name. */
  private List<Fa> faecherOf(Lk lk) {
    return data.auftraege.stream()
        .filter(a -> a.lk == lk)
        .map(a -> a.fa)
        .distinct()
        .sorted(Comparator.comparing((Fa f) -> f.name))
        .toList();
  }

  private Set<Kl> activeKlassenOf(Lk lk, Fa f) {
    return data.auftraege.stream()
        .filter(a -> a.lk == lk && a.fa == f && !a.stillgelegt)
        .map(a -> a.kl)
        .collect(Collectors.toSet());
  }

  private long activeCount(Lk lk, Fa f) {
    return activeKlassenOf(lk, f).size();
  }

  private Map<Integer, List<Kl>> klassenByJahrgang() {
    return activeKlassen().stream()
        .collect(
            Collectors.groupingBy(
                k -> k.jahrgang, java.util.TreeMap::new, Collectors.toList()));
  }

  // ---------------------------------------------------------------- stub data

  static final class Kl {
    final String name;
    final int jahrgang;
    boolean stillgelegt;

    Kl(int jahrgang, char zug) {
      this.jahrgang = jahrgang;
      this.name = jahrgang + String.valueOf(zug);
    }

    int order() {
      return jahrgang * 100 + name.charAt(name.length() - 1);
    }
  }

  static final class Fa {
    final String name;
    final String kuerzel;
    boolean stillgelegt;

    Fa(String name, String kuerzel) {
      this.name = name;
      this.kuerzel = kuerzel;
    }
  }

  static final class Lk {
    final String vorname;
    final String nachname;
    final String kuerzel;
    boolean stillgelegt;

    Lk(String vorname, String nachname, String kuerzel) {
      this.vorname = vorname;
      this.nachname = nachname;
      this.kuerzel = kuerzel;
    }

    String name() {
      return vorname + " " + nachname;
    }

    String label() {
      return kuerzel + " – " + name() + (stillgelegt ? " (stillgelegt)" : "");
    }
  }

  static final class La {
    final Lk lk;
    final Kl kl;
    final Fa fa;
    boolean stillgelegt;

    La(Lk lk, Kl kl, Fa fa) {
      this.lk = lk;
      this.kl = kl;
      this.fa = fa;
    }

    boolean verdeckt() {
      return !stillgelegt && (lk.stillgelegt || kl.stillgelegt || fa.stillgelegt);
    }

    String coverReason() {
      return lk.stillgelegt
          ? "Lehrkraft stillgelegt"
          : kl.stillgelegt ? "Klasse stillgelegt" : "Fach stillgelegt";
    }
  }

  static final class Data {
    private static final String KEY = "prototype.stammdaten";

    final List<Kl> klassen = new ArrayList<>();
    final List<Fa> faecher = new ArrayList<>();
    final List<Lk> lehrkraefte = new ArrayList<>();
    final List<La> auftraege = new ArrayList<>();
    int actions;

    static Data of(VaadinSession session) {
      Data d = (Data) session.getAttribute(KEY);
      return d != null ? d : reset(session);
    }

    static Data reset(VaadinSession session) {
      Data d = generate();
      session.setAttribute(KEY, d);
      return d;
    }

    Optional<La> active(Lk lk, Kl kl, Fa fa) {
      return auftraege.stream()
          .filter(a -> a.lk == lk && a.kl == kl && a.fa == fa && !a.stillgelegt)
          .findFirst();
    }

    boolean hasStillgelegt(Lk lk, Kl kl, Fa fa) {
      return auftraege.stream()
          .anyMatch(a -> a.lk == lk && a.kl == kl && a.fa == fa && a.stillgelegt);
    }

    /** Returns {newly erteilt, already there}. */
    int[] erteilen(Lk lk, Fa fa, Set<Kl> klassen) {
      int neu = 0;
      int vorhanden = 0;
      for (Kl kl : klassen) {
        if (active(lk, kl, fa).isPresent()) {
          vorhanden++;
        } else {
          auftraege.add(new La(lk, kl, fa));
          neu++;
        }
      }
      return new int[] {neu, vorhanden};
    }

    private static Data generate() {
      Data d = new Data();
      for (int jg = 5; jg <= 10; jg++) {
        for (char z = 'a'; z <= 'f'; z++) {
          d.klassen.add(new Kl(jg, z));
        }
      }
      String[][] f = {
        {"Deutsch", "D"}, {"Mathematik", "M"}, {"Englisch", "E"}, {"Französisch", "F"},
        {"Biologie", "Bio"}, {"Chemie", "Ch"}, {"Physik", "Ph"}, {"Erdkunde", "Ek"},
        {"Geschichte", "Ge"}, {"Politik", "Pk"}, {"Kunst", "Ku"}, {"Musik", "Mu"},
        {"Sport", "Sp"}, {"Religion", "Rel"}, {"Informatik", "Inf"}, {"Latein", "L"}
      };
      for (String[] x : f) {
        d.faecher.add(new Fa(x[0], x[1]));
      }
      String[] vor = {
        "Anna", "Bernd", "Clara", "Dirk", "Eva", "Frank", "Gabi", "Heiko", "Ines", "Jan",
        "Katrin", "Lars", "Maria", "Nils", "Olga", "Peter", "Rita", "Sven", "Tanja", "Uwe"
      };
      String[] nach = {
        "Berg", "Schmidt", "Wagner", "Becker", "Hoffmann", "Schulz", "Koch", "Richter",
        "Klein", "Wolf", "Neumann", "Schwarz", "Zimmermann", "Braun", "Krüger", "Hartmann",
        "Lange", "Werner", "Krause", "Meier", "Lehmann", "Huber", "Mayer", "Herrmann",
        "König", "Walter", "Kaiser", "Fuchs", "Peters", "Lang", "Scholz", "Möller", "Weiß",
        "Jung", "Hahn", "Vogel", "Friedrich", "Keller", "Günther", "Frank"
      };
      Set<String> used = new HashSet<>();
      for (int i = 0; i < 80; i++) {
        String n = nach[i % nach.length];
        String v = vor[(i * 7) % vor.length];
        String base = n.substring(0, 3).toUpperCase().replace("Ö", "OE").replace("Ü", "UE");
        String k = base;
        int c = 2;
        while (!used.add(k)) {
          k = base + c++;
        }
        d.lehrkraefte.add(new Lk(v, n, k));
      }
      d.lehrkraefte.sort(Comparator.comparing((Lk l) -> l.kuerzel));

      // Each Lehrkraft teaches two Fächer; per Fach a round-robin over its Lehrkräfte.
      Map<Fa, List<Lk>> byFach = new HashMap<>();
      for (int i = 0; i < d.lehrkraefte.size(); i++) {
        Lk lk = d.lehrkraefte.get(i);
        Fa a = d.faecher.get(i % 16);
        Fa b = d.faecher.get((i * 7 + 3) % 16);
        byFach.computeIfAbsent(a, x -> new ArrayList<>()).add(lk);
        if (b != a) {
          byFach.computeIfAbsent(b, x -> new ArrayList<>()).add(lk);
        }
      }
      Map<Fa, Integer> cursor = new HashMap<>();
      for (Kl kl : d.klassen) {
        for (String kz : stundentafel(kl.jahrgang)) {
          Fa fa = d.faecher.stream().filter(x -> x.kuerzel.equals(kz)).findFirst().orElseThrow();
          List<Lk> candidates = byFach.get(fa);
          int i = cursor.merge(fa, 1, Integer::sum);
          // Keep a Lehrkraft on adjacent Klassen of the same Jahrgang, like a real Verteilung.
          Lk lk = candidates.get((i / 3) % candidates.size());
          d.auftraege.add(new La(lk, kl, fa));
        }
      }
      // One Lehrkraft already stillgelegt, to show verdeckte Lehraufträge.
      d.lehrkraefte.get(7).stillgelegt = true;
      return d;
    }

    private static List<String> stundentafel(int jahrgang) {
      List<String> core = List.of("D", "M", "E", "Sp", "Rel");
      List<String> rest =
          switch (jahrgang) {
            case 5, 6 -> List.of("Bio", "Ek", "Ku", "Mu", "Ge");
            case 7, 8 -> List.of("Bio", "Ph", "Ge", "Ku", "F");
            default -> List.of("Ch", "Ph", "Ge", "Pk", "Inf");
          };
      List<String> all = new ArrayList<>(core);
      all.addAll(rest);
      return all;
    }
  }
}
