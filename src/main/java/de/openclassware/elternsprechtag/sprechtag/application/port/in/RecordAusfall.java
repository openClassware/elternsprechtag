package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use case: bulk action "Lehrkraft fällt aus" (Issue #156) — the Organizer marks one or several
 * Termine of a Lehrkraft at a veröffentlichter Sprechtag as entfallen. An active Buchung hanging on
 * one is storniert along with it, its Familie gets a Benachrichtigung in one mail.
 *
 * <p>The building block is the <b>Termin</b>, not the Lehrkraft: {@link #recordAusfall} takes a
 * list of Termin ids and checks no affiliation to a Lehrkraft. "Lehrkraft fällt aus" is the story
 * the Ausfall dialog tells about a selection of Termine, not the contract of this port.
 */
public interface RecordAusfall {

  /**
   * The offer of the Ausfall dialog: all Slots of this Lehrkraft at this Sprechtag, chronological,
   * and whether the Familien can make a new Buchung themselves after the Ausfall. A read model like
   * {@code ViewBuchungOptions}: it may be outdated, the decision is made anew at the aggregate.
   */
  Offer offer(UUID sprechtagId, UUID lehrkraftId);

  /**
   * Marks the named Termine as entfallen. Already entfallene Termine are silently skipped, a single
   * failing Termin does not stop the run — the others stay committed. The dispatch of the Ausfall
   * mail runs after the commit and asynchronously; this call does not wait for it.
   *
   * @return the number of Termine actually entfallen and of the notified addresses — the real
   *     result, not the size of the selection
   * @throws SprechtagNotVeroeffentlichtException if the Sprechtag of the Termine is not
   *     veröffentlicht. The check lies here and not only in the user interface: the Auswertung
   *     route is reachable by URL for every Sprechtag status
   */
  Result recordAusfall(List<UUID> terminIds);

  /** State of a Slot from the point of view of the Ausfall bulk action. */
  enum SlotState {
    BUCHBAR,
    VERGEBEN,
    ENTFALLEN
  }

  /**
   * A Slot in the Ausfall dialog. {@code schuelerName}, {@code elternName} and {@code
   * empfaengerKey} are only set at {@link SlotState#VERGEBEN}, otherwise {@code null}. The
   * Empfänger key stands for address and Schüler (ADR 0007) and is not displayed — it only serves
   * the local counting of affected Schüler in the selection model of the dialog.
   */
  record SlotRow(
      UUID terminId,
      LocalTime time,
      SlotState state,
      String schuelerName,
      String elternName,
      String empfaengerKey) {}

  /**
   * What the Ausfall dialog shows. {@code nachbuchbar} means: the Sprechtag still accepts
   * Elternbuchungen now — the Ausfall mail then carries the Zugangs-Link (Issue #109). After that
   * the school office assigns replacement Termine through the Nachtragen.
   */
  record Offer(List<SlotRow> slots, boolean nachbuchbar) {

    public Offer {
      slots = List.copyOf(slots);
    }
  }

  /** How many Termine have actually become entfallen and how many addresses were notified. */
  record Result(int entfalleneTermine, int notifiedEmpfaenger) {}
}
