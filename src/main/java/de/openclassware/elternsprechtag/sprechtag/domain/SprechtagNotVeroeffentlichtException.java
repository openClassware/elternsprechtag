package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The operation requires a veröffentlichter Sprechtag, and this one is not.
 *
 * <p>For the Storno that means: after the Abschluss of a Sprechtag, "buchbar again" would be a lie
 * — nobody makes a Buchung any more. A deletion request after that is the Anonymisierung of a
 * Buchung, not its Storno (`ABDECKUNG.md`, Phase 6).
 */
public class SprechtagNotVeroeffentlichtException extends RuntimeException {

  public SprechtagNotVeroeffentlichtException(String message) {
    super(message);
  }
}
