package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The Buchungsziel names a different Lehrkraft than the Termin. No conflict of the domain, but a
 * contradictory order — hence an {@link IllegalArgumentException} that no user interface has to
 * handle kindly.
 */
public class ForeignLehrkraftException extends IllegalArgumentException {

  public ForeignLehrkraftException(String message) {
    super(message);
  }
}
