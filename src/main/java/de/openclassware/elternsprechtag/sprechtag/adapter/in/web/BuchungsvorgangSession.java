package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The "cart" of the Eltern view: holds the Lehrkraft options of the selected Klasse, the currently
 * opened Lehrkraft and per Lehrauftrag the selected Slot with its Notiz — and encapsulates the
 * decision logic (Slot state incl. Zeitkonflikt, availability per Lehrkraft, cleaning up after a
 * conflict, building the request).
 *
 * <p>Deliberately <b>Vaadin-free</b>, so that the logic can be unit-tested without UI. The view
 * holds an instance, calls the methods and only renders the result.
 */
class BuchungsvorgangSession {

  /** State of a Slot from the point of view of the current selection. */
  enum SlotState {
    BUCHBAR,
    NOT_BUCHBAR,
    SELECTED,
    ZEITKONFLIKT
  }

  /**
   * What a Lehrkraft still offers at all — independent of the own selection. "None buchbar" means:
   * there are Slots, none is buchbar; whether vergeben or entfallen is deliberately not
   * distinguished by the Eltern view.
   */
  enum Availability {
    BUCHBAR,
    NONE_BUCHBAR,
    NO_TERMINE
  }

  /** Lehrkraft selection of the selected Klasse; only filled after the Klasse has been selected. */
  private List<LehrkraftOption> lehrkraftOptions = List.of();

  /** Currently opened Lehrkraft in step 3. */
  private LehrkraftOption activeLehrkraft;

  /**
   * One selection in the cart: the Slot of this Lehrkraft and the Notiz hanging on it ({@code null}
   * as long as none has been written). Both sit in one value, so that the Notiz cannot even be
   * maintained — and forgotten in the process — separately from its selection.
   */
  private record Selection(SlotOption slot, String notiz) {}

  /** Selection per Lehrauftrag (key = lehrauftragId), in selection order. */
  private final Map<UUID, Selection> selection = new LinkedHashMap<>();

  /** New Klasse selected: replace the options and discard the selection completely. */
  void reset(List<LehrkraftOption> options) {
    this.lehrkraftOptions = options;
    this.activeLehrkraft = null;
    this.selection.clear();
  }

  /**
   * After a Buchung conflict: set the options anew, throw Slots meanwhile vergeben or vanished out
   * of the selection and resolve the active Lehrkraft anew (can become {@code null}).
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
   * Select a Slot of the active Lehrkraft (replaces an earlier selection for the same Lehrkraft).
   * Whoever only corrects the time keeps the Notiz.
   */
  void select(SlotOption slot) {
    UUID lehrauftragId = activeLehrkraft.lehrauftragId();
    Selection previous = selection.get(lehrauftragId);
    selection.put(lehrauftragId, new Selection(slot, previous == null ? null : previous.notiz()));
  }

  /** Cancel the selection of the active Lehrkraft. */
  void deselect() {
    remove(activeLehrkraft.lehrauftragId());
  }

  /** Remove the selection of any Lehrkraft (e.g. from the summary). */
  void remove(UUID lehrauftragId) {
    selection.remove(lehrauftragId);
  }

  /**
   * Set the Notiz of the Lehrkraft; empty text counts as no Notiz. The text is deliberately
   * <b>not</b> trimmed here — the call comes at every keystroke, and a trim in the middle would let
   * model and input field drift apart. It is trimmed only at the border, in {@link #toWuensche()}.
   * Without a selection there is nothing the Notiz could hang on — the call then has no effect.
   */
  void setNotiz(UUID lehrauftragId, String text) {
    Selection selected = selection.get(lehrauftragId);
    if (selected == null) {
      return;
    }
    selection.put(
        lehrauftragId,
        new Selection(selected.slot(), text == null || text.isBlank() ? null : text));
  }

  /** Notiz of the Lehrkraft — never {@code null}, so that the view can display it directly. */
  String notiz(UUID lehrauftragId) {
    Selection selected = selection.get(lehrauftragId);
    return selected == null || selected.notiz() == null ? "" : selected.notiz();
  }

  SlotOption selectedSlot(UUID lehrauftragId) {
    Selection selected = selection.get(lehrauftragId);
    return selected == null ? null : selected.slot();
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
   * Availability of a Lehrkraft. A Zeitkonflikt with the own selection does not count: the
   * Lehrkraft then still has something buchbar, only not at this time.
   */
  Availability availability(LehrkraftOption lehrkraft) {
    if (lehrkraft.slots().isEmpty()) {
      return Availability.NO_TERMINE;
    }
    return lehrkraft.slots().stream().anyMatch(SlotOption::buchbar)
        ? Availability.BUCHBAR
        : Availability.NONE_BUCHBAR;
  }

  /** State of a Slot relative to the active Lehrkraft and to the selection so far. */
  SlotState slotState(SlotOption slot) {
    if (!slot.buchbar()) {
      // The port only says "not buchbar"; the Eltern view knows one representation for it so far.
      // As soon as "entfällt" gets words of its own (ABDECKUNG.md line 230), it branches here.
      return SlotState.NOT_BUCHBAR;
    }
    SlotOption selected = selectedSlot(activeLehrkraft.lehrauftragId());
    if (selected != null && selected.terminId().equals(slot.terminId())) {
      return SlotState.SELECTED;
    }
    // Zeitkonflikt: the same point in time is already selected for another Lehrkraft.
    for (Map.Entry<UUID, Selection> entry : selection.entrySet()) {
      if (!entry.getKey().equals(activeLehrkraft.lehrauftragId())
          && entry.getValue().slot().time().equals(slot.time())) {
        return SlotState.ZEITKONFLIKT;
      }
    }
    return SlotState.BUCHBAR;
  }

  /**
   * Selected Slots as Wünsche (Lehrauftrag → Termin → Notiz). Every Wunsch carries the Notiz of its
   * Lehrkraft, trimmed here; without text it stays {@code null}.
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

  /** Throws selections that have become invalid — along with their Notizen — out of the cart. */
  private void pruneInvalid() {
    selection.entrySet().removeIf(entry -> !isBuchbar(entry.getKey(), entry.getValue()));
  }

  /** Is the selected Lehrkraft still in the options, and is its Termin still buchbar? */
  private boolean isBuchbar(UUID lehrauftragId, Selection selected) {
    LehrkraftOption lehrkraft = findLehrkraft(lehrauftragId);
    return lehrkraft != null
        && lehrkraft.slots().stream()
            .anyMatch(slot -> slot.terminId().equals(selected.slot().terminId()) && slot.buchbar());
  }

  private LehrkraftOption findLehrkraft(UUID lehrauftragId) {
    return lehrkraftOptions.stream()
        .filter(lehrkraft -> lehrkraft.lehrauftragId().equals(lehrauftragId))
        .findFirst()
        .orElse(null);
  }
}
