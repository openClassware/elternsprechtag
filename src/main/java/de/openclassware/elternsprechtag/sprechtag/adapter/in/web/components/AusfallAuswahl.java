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
class AusfallAuswahl {

  private final List<SlotRow> slots;
  private final Set<UUID> ausgewaehlt = new LinkedHashSet<>();

  AusfallAuswahl(List<SlotRow> slots) {
    this.slots = List.copyOf(slots);
  }

  List<SlotRow> slots() {
    return slots;
  }

  /** Bereits entfallene Slots sind sichtbar, aber nicht wählbar. */
  boolean istWaehlbar(SlotRow slot) {
    return slot.state() != SlotState.ENTFALLEN;
  }

  boolean istGewaehlt(SlotRow slot) {
    return ausgewaehlt.contains(slot.terminId());
  }

  void toggle(SlotRow slot) {
    if (!istWaehlbar(slot)) {
      return;
    }
    if (!ausgewaehlt.remove(slot.terminId())) {
      ausgewaehlt.add(slot.terminId());
    }
  }

  /** Wählt alle wählbaren Slots — der häufige Ganztags-Ausfall kostet damit einen Klick. */
  void waehleAlle() {
    for (SlotRow slot : slots) {
      if (istWaehlbar(slot)) {
        ausgewaehlt.add(slot.terminId());
      }
    }
  }

  void waehleKeine() {
    ausgewaehlt.clear();
  }

  boolean hatAuswahl() {
    return !ausgewaehlt.isEmpty();
  }

  int anzahlTermine() {
    return ausgewaehlt.size();
  }

  /**
   * Geschätzte Anzahl betroffener Kinder — je Adresse und Kind, wie der Versand (ADR 0007): ein Kind
   * mit zwei ausgewählten Slots zählt einmal. Freie Slots ohne Empfänger-Schlüssel zählen nicht mit.
   */
  int anzahlKinder() {
    Set<String> empfaenger = new LinkedHashSet<>();
    for (SlotRow slot : slots) {
      if (ausgewaehlt.contains(slot.terminId()) && slot.empfaengerKey() != null) {
        empfaenger.add(slot.empfaengerKey());
      }
    }
    return empfaenger.size();
  }

  List<UUID> gewaehlteTerminIds() {
    return List.copyOf(ausgewaehlt);
  }
}
