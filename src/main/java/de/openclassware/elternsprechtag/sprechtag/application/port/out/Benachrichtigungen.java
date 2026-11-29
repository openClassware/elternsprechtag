package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.util.List;

/**
 * Exit for the messages to the Familien. The adapter behind it words, bundles per Schüler at one
 * address (ADR 0007) and sends — and reports back per message which Buchungen it carried and how it
 * turned out (Issue #110). What of it is recorded is decided by the use case.
 *
 * <p>Every method is best-effort: a failure of one message does not hold up the others and does not
 * throw, but stands as {@link ZustellungResult#FEHLGESCHLAGEN} in the result. A message that could
 * not come into being in the first place (the Sprechtag has disappeared in the meantime) is missing
 * from the result.
 */
public interface Benachrichtigungen {

  /** Confirms the Buchungen of an operation with one message to the address stored there. */
  List<Dispatch> sendBuchungsbestaetigung(List<BuchungId> buchungen, Reason reason);

  /** Sends an Erinnerung of these Buchungen — one message per Sprechtag, address and Schüler. */
  List<Dispatch> sendErinnerung(List<BuchungId> buchungen);

  /** Sends the Absage to all active Buchungen of this Sprechtag, once per address and Schüler. */
  List<Dispatch> sendAbsage(SprechtagId sprechtag);

  /**
   * Reports the Ausfall of these Buchungen (which just became entfallen) — one message per
   * Sprechtag, address and Schüler. If {@code nachbuchbar}, the message leads back into the Buchung
   * through the Zugangs-Link.
   */
  List<Dispatch> sendAusfall(List<BuchungId> buchungen, boolean nachbuchbar);

  /**
   * A message: the Buchungen it carried and its outcome. Its result holds for every one of these
   * Buchungen.
   */
  record Dispatch(List<BuchungId> buchungen, ZustellungResult result) {

    public Dispatch {
      buchungen = List.copyOf(buchungen);
    }
  }
}
