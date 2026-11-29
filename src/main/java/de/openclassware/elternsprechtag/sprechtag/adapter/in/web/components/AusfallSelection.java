package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Auswahl-Modell des {@link AusfallDialog} (Sammelaktion „Lehrkraft fällt aus", Issue #156): hält
 * die Slot-Liste einer Lehrkraft und die aktuelle Auswahl, leitet daraus „N Termine, etwa M
 * Kinder" lokal ab — keine Query je Checkbox-Klick.
 *
 * <p>Bewusst <b>Vaadin-frei</b>, damit die Auswahl-Logik ohne UI unit-testbar ist. Der Dialog hält
 * eine Instanz, ruft die Methoden und rendert nur das Ergebnis. Die Vorschauzahl der Kinder ist
 * eine Schätzung auf dem Read-Modell, mit dem der Dialog geöffnet wurde; verbindlich entschieden
 * wird beim Bestätigen erneut am Aggregat.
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

  /** Bereits entfallene Slots sind sichtbar, aber nicht wählbar. */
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

  /** Wählt alle wählbaren Slots — der häufige Ganztags-Ausfall kostet damit einen Klick. */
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
   * Geschätzte Anzahl betroffener Kinder — je Adresse und Kind, wie der Versand (ADR 0007): ein Kind
   * mit zwei ausgewählten Slots zählt einmal. Freie Slots ohne Empfänger-Schlüssel zählen nicht mit.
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
