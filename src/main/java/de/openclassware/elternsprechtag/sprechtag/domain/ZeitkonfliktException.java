package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * A Buchungsvorgang wishes for two Termine at the same time of day — one cannot sit at two tables
 * at once.
 *
 * <p>The rule is a statement about several {@link Termin}e and can therefore not be checked at the
 * single aggregate; it belongs into the Buchungsvorgang itself (ADR 0005). Holds only within one
 * Buchungsvorgang — two Familien may make a Buchung for the same time of day with different
 * Lehrkräfte in separate Buchungsvorgänge.
 */
public class ZeitkonfliktException extends RuntimeException {

  public ZeitkonfliktException(String message) {
    super(message);
  }
}
