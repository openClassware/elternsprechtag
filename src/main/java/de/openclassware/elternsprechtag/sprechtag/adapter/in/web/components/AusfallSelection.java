package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Selection model of the {@link AusfallDialog} (bulk action "Lehrkraft fällt aus", Issue #156):
 * holds the Slot list of a Lehrkraft and the current selection, derives "N Termine, about M
 * Schüler" from it locally — no query per checkbox click.
 *
 * <p>Deliberately <b>Vaadin-free</b>, so that the selection logic can be unit-tested without UI.
 * The dialog holds an instance, calls the methods and only renders the result. The preview number
 * of Schüler is an estimate on the read model the dialog was opened with; the binding decision is
 * made again at the aggregate on confirmation.
 */
class AusfallSelection {

  private final List<SlotRow> slots;
  private final Set<UUID> selected = new LinkedHashSet<>();

  AusfallSelection(List<SlotRow> slots) {
    this.slots = List.copyOf(slots);
  }

  List<SlotRow> slots() {
    return slots;
  }

  /** Already entfallene Slots are visible but not selectable. */
  boolean isSelectable(SlotRow slot) {
    return slot.state() != SlotState.ENTFALLEN;
  }

  boolean isSelected(SlotRow slot) {
    return selected.contains(slot.terminId());
  }

  void toggle(SlotRow slot) {
    if (!isSelectable(slot)) {
      return;
    }
    if (!selected.remove(slot.terminId())) {
      selected.add(slot.terminId());
    }
  }

  /** Selects all selectable Slots — the frequent all-day Ausfall thereby costs one click. */
  void selectAll() {
    for (SlotRow slot : slots) {
      if (isSelectable(slot)) {
        selected.add(slot.terminId());
      }
    }
  }

  void selectNone() {
    selected.clear();
  }

  boolean hasSelection() {
    return !selected.isEmpty();
  }

  int terminCount() {
    return selected.size();
  }

  /**
   * Estimated number of affected Schüler — per address and Schüler, like the dispatch (ADR 0007): a
   * Schüler with two selected Slots counts once. Buchbare Slots without Empfänger key do not count.
   */
  int empfaengerCount() {
    Set<String> empfaenger = new LinkedHashSet<>();
    for (SlotRow slot : slots) {
      if (selected.contains(slot.terminId()) && slot.empfaengerKey() != null) {
        empfaenger.add(slot.empfaengerKey());
      }
    }
    return empfaenger.size();
  }

  List<UUID> selectedTerminIds() {
    return List.copyOf(selected);
  }
}
