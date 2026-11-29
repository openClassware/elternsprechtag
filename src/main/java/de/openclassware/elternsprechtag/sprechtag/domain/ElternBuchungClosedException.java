package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The Zugangs-Link accepts no Buchung — the Anmeldeschluss has passed, or the Sprechtag is not (or
 * no longer) veröffentlicht (Issue #122). One exception for both cases, because the Eltern view
 * does the same in both: reject and check the access anew.
 *
 * <p>Only hits the submit by the Eltern. The Nachtragen by the Organizer stays open until the
 * Abschluss.
 */
public class ElternBuchungClosedException extends RuntimeException {

  public ElternBuchungClosedException(String message) {
    super(message);
  }
}
