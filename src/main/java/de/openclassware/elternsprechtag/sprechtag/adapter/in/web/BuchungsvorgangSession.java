package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Buchungs-„Warenkorb" der Eltern-View: hält die Lehrkraft-Optionen der gewählten Klasse, die
 * aktuell aufgeklappte Lehrkraft und je Lehrauftrag den gewählten Slot samt seiner Notiz — und
 * kapselt die Entscheidungslogik (Slot-Zustand inkl. Zeitkonflikt, Verfügbarkeit je Lehrkraft,
 * Aufräumen nach Konflikt, Anfrage-Bau).
 *
 * <p>Bewusst <b>Vaadin-frei</b>, damit die Logik ohne UI unit-testbar ist. Der View hält eine
 * Instanz, ruft die Methoden und rendert nur das Ergebnis.
 */
class BuchungsvorgangSession {

  /** Zustand eines Slots aus Sicht der aktuellen Auswahl. */
  enum SlotState {
    BUCHBAR,
    NOT_BUCHBAR,
    SELECTED,
    ZEITKONFLIKT
  }

  /**
   * Was eine Lehrkraft überhaupt noch anbietet — unabhängig von der eigenen Auswahl. „Nichts frei"
   * heißt: Slots gibt es, keiner ist buchbar; ob vergeben oder entfallen, unterscheidet die
   * Eltern-Ansicht bewusst nicht.
   */
  enum Availability {
    BUCHBAR,
    NONE_BUCHBAR,
    NO_TERMINE
  }

  /** Lehrkraft-Auswahl der gewählten Klasse; erst nach Klassenwahl befüllt. */
  private List<LehrkraftOption> lehrkraftOptions = List.of();

  /** Aktuell aufgeklappte Lehrkraft in Schritt 3. */
  private LehrkraftOption activeLehrkraft;

  /**
   * Eine Wahl im Warenkorb: der Slot dieser Lehrkraft und die Notiz, die daran hängt
   * ({@code null}, solange keine geschrieben wurde). Beides sitzt in einem Wert, damit die Notiz
   * gar nicht erst getrennt von ihrer Wahl gepflegt — und dabei vergessen — werden kann.
   */
  private record Selection(SlotOption slot, String notiz) {}

  /** Wahl je Lehrauftrag (Schlüssel = lehrauftragId), in Auswahl-Reihenfolge. */
  private final Map<UUID, Selection> selection = new LinkedHashMap<>();

  /** Neue Klasse gewählt: Optionen ersetzen und Auswahl komplett verwerfen. */
  void reset(List<LehrkraftOption> options) {
    this.lehrkraftOptions = options;
    this.activeLehrkraft = null;
    this.selection.clear();
  }

  /**
   * Nach einem Buchungskonflikt: Optionen neu setzen, zwischenzeitlich vergebene/verschwundene
   * Slots aus der Auswahl werfen und die aktive Lehrkraft neu auflösen (kann {@code null} werden).
   */
  void reload(List<LehrkraftOption> options) {
    this.lehrkraftOptions = options;
    pruneInvalid();
    if (activeLehrkraft != null) {
      activeLehrkraft = findLehrkraft(activeLehrkraft.lehrauftragId());
    }
  }

  List<LehrkraftOption> options() {
    return lehrkraftOptions;
  }

  boolean hasOptions() {
    return !lehrkraftOptions.isEmpty();
  }

  void setActive(LehrkraftOption lehrkraft) {
    this.activeLehrkraft = lehrkraft;
  }

  LehrkraftOption active() {
    return activeLehrkraft;
  }

  boolean isActive(LehrkraftOption lehrkraft) {
    return activeLehrkraft != null
        && activeLehrkraft.lehrauftragId().equals(lehrkraft.lehrauftragId());
  }

  /**
   * Slot der aktiven Lehrkraft wählen (ersetzt eine frühere Wahl für dieselbe Lehrkraft). Wer nur
   * die Uhrzeit korrigiert, behält seine Notiz.
   */
  void select(SlotOption slot) {
    UUID lehrauftragId = activeLehrkraft.lehrauftragId();
    Selection previous = selection.get(lehrauftragId);
    selection.put(lehrauftragId, new Selection(slot, previous == null ? null : previous.notiz()));
  }

  /** Wahl der aktiven Lehrkraft aufheben. */
  void deselect() {
    remove(activeLehrkraft.lehrauftragId());
  }

  /** Wahl einer beliebigen Lehrkraft entfernen (z. B. aus der Zusammenfassung). */
  void remove(UUID lehrauftragId) {
    selection.remove(lehrauftragId);
  }

  /**
   * Notiz der Lehrkraft setzen; leerer Text zählt als keine Notiz. Der Text wird hier bewusst
   * <b>nicht</b> beschnitten — der Aufruf kommt bei jedem Tastendruck, und ein Trim mittendrin
   * ließe Modell und Eingabefeld auseinanderlaufen. Beschnitten wird erst an der Grenze, in
   * {@link #toWuensche()}. Ohne Wahl gibt es nichts, woran die Notiz hängen könnte — der Aufruf
   * verpufft dann.
   */
  void setNotiz(UUID lehrauftragId, String text) {
    Selection chosen = selection.get(lehrauftragId);
    if (chosen == null) {
      return;
    }
    selection.put(
        lehrauftragId, new Selection(chosen.slot(), text == null || text.isBlank() ? null : text));
  }

  /** Notiz der Lehrkraft — nie {@code null}, damit der View sie direkt anzeigen kann. */
  String notiz(UUID lehrauftragId) {
    Selection chosen = selection.get(lehrauftragId);
    return chosen == null || chosen.notiz() == null ? "" : chosen.notiz();
  }

  SlotOption selectedSlot(UUID lehrauftragId) {
    Selection chosen = selection.get(lehrauftragId);
    return chosen == null ? null : chosen.slot();
  }

  boolean isSelected(UUID lehrauftragId) {
    return selection.containsKey(lehrauftragId);
  }

  boolean hasSelection() {
    return !selection.isEmpty();
  }

  int selectionCount() {
    return selection.size();
  }

  /**
   * Verfügbarkeit einer Lehrkraft. Ein Zeitkonflikt mit der eigenen Auswahl zählt nicht: Die
   * Lehrkraft hat dann noch etwas frei, nur nicht zu dieser Uhrzeit.
   */
  Availability availability(LehrkraftOption lehrkraft) {
    if (lehrkraft.slots().isEmpty()) {
      return Availability.NO_TERMINE;
    }
    return lehrkraft.slots().stream().anyMatch(SlotOption::buchbar)
        ? Availability.BUCHBAR
        : Availability.NONE_BUCHBAR;
  }

  /** Zustand eines Slots relativ zur aktiven Lehrkraft und zur bisherigen Auswahl. */
  SlotState slotState(SlotOption slot) {
    if (!slot.buchbar()) {
      // Der Port sagt nur „nicht buchbar"; die Eltern-Ansicht kennt dafür bislang eine Darstellung.
      // Sobald „entfällt" eigene Wörter bekommt (ABDECKUNG.md Z. 230), verzweigt es hier.
      return SlotState.NOT_BUCHBAR;
    }
    SlotOption chosen = selectedSlot(activeLehrkraft.lehrauftragId());
    if (chosen != null && chosen.terminId().equals(slot.terminId())) {
      return SlotState.SELECTED;
    }
    // Konflikt: derselbe Zeitpunkt ist bereits für eine andere Lehrkraft gewählt.
    for (Map.Entry<UUID, Selection> entry : selection.entrySet()) {
      if (!entry.getKey().equals(activeLehrkraft.lehrauftragId())
          && entry.getValue().slot().time().equals(slot.time())) {
        return SlotState.ZEITKONFLIKT;
      }
    }
    return SlotState.BUCHBAR;
  }

  /**
   * Gewählte Slots als Buchungswünsche (Lehrauftrag → Termin → Notiz). Jeder Wunsch trägt die
   * Notiz seiner Lehrkraft, hier beschnitten; ohne Text bleibt sie {@code null}.
   */
  List<BuchungsWunsch> toWuensche() {
    return selection.entrySet().stream()
        .map(
            entry ->
                new BuchungsWunsch(
                    entry.getKey(),
                    entry.getValue().slot().terminId(),
                    trimmed(entry.getValue().notiz())))
        .toList();
  }

  private static String trimmed(String notiz) {
    return notiz == null ? null : notiz.trim();
  }

  /** Wirft ungültig gewordene Wahlen — samt ihrer Notizen — aus dem Warenkorb. */
  private void pruneInvalid() {
    selection.entrySet().removeIf(entry -> !isBuchbar(entry.getKey(), entry.getValue()));
  }

  /** Steht die gewählte Lehrkraft noch in den Optionen, und ist ihr Termin noch frei? */
  private boolean isBuchbar(UUID lehrauftragId, Selection chosen) {
    LehrkraftOption lehrkraft = findLehrkraft(lehrauftragId);
    return lehrkraft != null
        && lehrkraft.slots().stream()
            .anyMatch(slot -> slot.terminId().equals(chosen.slot().terminId()) && slot.buchbar());
  }

  private LehrkraftOption findLehrkraft(UUID lehrauftragId) {
    return lehrkraftOptions.stream()
        .filter(lehrkraft -> lehrkraft.lehrauftragId().equals(lehrauftragId))
        .findFirst()
        .orElse(null);
  }
}
