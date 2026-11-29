package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStillActiveException;
import java.util.UUID;

/**
 * Use case: the Organizer removes the Angaben of a single Buchung — the deletion request of a
 * Familie (Issue #129). The Anonymisierung after expiry of the Aufbewahrungsfrist, brought forward
 * to one Buchung: the Familie gives way to a Pseudonym, the Notiz is dropped, status and occupancy
 * stay — the utilization figure stays undistorted.
 *
 * <p>Exactly one Buchung, no Familie: further Termine of the same Familie are removed by the
 * Organizer one by one. There is deliberately no log of who removed them — only the point in time
 * at the Buchung. Nothing is sent.
 */
public interface AngabenEntfernen {

  /**
   * Removes the Angaben of the Buchung. A Buchung whose Angaben have already been dropped stays
   * unchanged — a second click from an old tab is no error.
   *
   * @throws BuchungNotFoundException if the Buchung does not exist
   * @throws BuchungStillActiveException if it still holds at a veröffentlichter Sprechtag — there
   *     the deletion request is a Storno with entfernte Angaben ({@link Stornieren})
   */
  void angabenEntfernen(UUID buchungId);
}
