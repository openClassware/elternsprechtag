package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import java.util.UUID;

/**
 * Use case: the Organizer takes a Buchung back — the only way to a Storno in the product.
 *
 * <p>Eltern deliberately do not stornieren themselves: they call, the Organizer takes the Buchung
 * out of the plan (`ABDECKUNG.md`, Phase 3). The Storno sends <b>nothing</b> — no domain event, no
 * mail. The occasion is practically always the call of the Familie; with a typing error in the
 * address a mail would go to a third party once more, with a deletion request it would be absurd.
 */
public interface Stornieren {

  /**
   * Takes the Buchung back: it goes to {@code STORNIERT}, its Termin is buchbar again afterwards.
   *
   * <p>With {@code angabenEntfernen} the Angaben of the Familie are dropped in the same go — the
   * deletion request before the Sprechtag (Issue #129). The same Anonymisierung as after expiry of
   * the Aufbewahrungsfrist; without the check mark the Angaben stay until then.
   *
   * @throws BuchungNotFoundException if the Buchung does not exist
   * @throws BuchungAlreadyStorniertException if it is not (or no longer) the active Buchung of its
   *     Termin — a second Storno of the same row fails and leaves a Termin that got a new Buchung
   *     in the meantime untouched. The same exception carries the version conflict if two tabs
   *     stornieren the row at the same time
   * @throws SprechtagNotVeroeffentlichtException if its Sprechtag is not veröffentlicht. The check
   *     lies here and not only in the user interface: the Auswertung route is reachable by URL for
   *     every Sprechtag status
   */
  void stornieren(UUID buchungId, boolean angabenEntfernen);
}
