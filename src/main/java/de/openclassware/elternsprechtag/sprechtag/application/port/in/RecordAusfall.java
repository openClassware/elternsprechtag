package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use Case: Sammelaktion „Lehrkraft fällt aus" (Issue #156) — der Organizer lässt einen oder
 * mehrere Termine einer Lehrkraft an einem veröffentlichten Sprechtag entfallen. Eine daran
 * hängende aktive Buchung wird mit-storniert, ihre Familie in einer Mail benachrichtigt.
 *
 * <p>Der Baustein ist der <b>Termin</b>, nicht die Lehrkraft: {@link #recordAusfall} nimmt eine
 * Liste von Termin-Ids entgegen und prüft keine Lehrkraft-Zugehörigkeit. „Lehrkraft fällt aus" ist
 * die Erzählung des Ausfall-Dialogs über eine Terminauswahl, nicht der Vertrag dieses Ports.
 */
public interface RecordAusfall {

  /**
   * Das Angebot des Ausfall-Dialogs: alle Slots dieser Lehrkraft an diesem Sprechtag, chronologisch,
   * und ob die Familien nach dem Ausfall selbst neu buchen können. Ein Read-Modell wie {@code
   * Buchungsoptionen}: Es darf veraltet sein, die Entscheidung fällt erneut am Aggregat.
   */
  Offer offer(UUID sprechtagId, UUID lehrkraftId);

  /**
   * Lässt die genannten Termine entfallen. Bereits entfallene Termine werden still übersprungen,
   * ein einzelner scheiternder Termin stoppt den Lauf nicht — die übrigen bleiben festgeschrieben.
   * Der Versand der Ausfall-Mail läuft nach Commit und asynchron; dieser Aufruf wartet nicht darauf.
   *
   * @return die Anzahl tatsächlich entfallener Termine und der benachrichtigten Adressen — das
   *     echte Ergebnis, nicht die Größe der Auswahl
   * @throws SprechtagNotVeroeffentlichtException wenn der Sprechtag der Termine nicht
   *     veröffentlicht ist. Die Prüfung liegt hier und nicht nur in der Oberfläche: Die
   *     Auswertungs-Route ist per URL für jeden Sprechtag-Status erreichbar
   */
  Result recordAusfall(List<UUID> terminIds);

  /** Zustand eines Slots aus Sicht der Ausfall-Sammelaktion. */
  enum SlotState {
    BUCHBAR,
    VERGEBEN,
    ENTFALLEN
  }

  /**
   * Ein Slot im Ausfall-Dialog. {@code schuelerName}, {@code elternName} und
   * {@code empfaengerSchluessel} sind nur bei {@link SlotState#VERGEBEN} gesetzt, sonst
   * {@code null}. Der Empfänger-Schlüssel steht für Adresse und Kind (ADR 0007) und wird nicht angezeigt — er
   * dient nur der lokalen Zählung betroffener Kinder im Auswahl-Modell des Dialogs.
   */
  record SlotRow(
      UUID terminId,
      LocalTime time,
      SlotState state,
      String schuelerName,
      String elternName,
      String empfaengerKey) {}

  /**
   * Was der Ausfall-Dialog zeigt. {@code nachbuchbar} heißt: Der Sprechtag nimmt jetzt noch
   * Elternbuchungen an — die Ausfall-Mail trägt dann den Elternlink (Issue #109). Danach vergibt das
   * Sekretariat Ersatztermine über den Nachtrag.
   */
  record Offer(List<SlotRow> slots, boolean nachbuchbar) {

    public Offer {
      slots = List.copyOf(slots);
    }
  }

  /** Wie viele Termine tatsächlich entfallen sind und wie viele Adressen benachrichtigt wurden. */
  record Result(int entfalleneTermine, int notifiedEmpfaenger) {}
}
