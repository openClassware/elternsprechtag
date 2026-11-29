package de.openclassware.elternsprechtag.sprechtag.domain;

/** The named Buchung does not belong to this Termin. */
public class BuchungNotFoundException extends RuntimeException {

  public BuchungNotFoundException(String message) {
    super(message);
  }
}
