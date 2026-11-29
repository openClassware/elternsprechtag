package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The named Buchung is not (or no longer) the active Buchung of its Termin — only a Zusage that
 * still holds can be storniert.
 *
 * <p>The case is no mere formalism: after a Storno another Familie can make a Buchung on the Slot
 * that has become buchbar. A second click on the same row in an old browser tab that was not
 * reloaded is then meant to fail and not to silently do nothing.
 */
public class BuchungAlreadyStorniertException extends RuntimeException {

  public BuchungAlreadyStorniertException(String message) {
    super(message);
  }
}
