package de.openclassware.elternsprechtag.sprechtag.domain;

/** Die genannte Buchung gehört nicht zu diesem Termin. */
public class BuchungNotFoundException extends RuntimeException {

  public BuchungNotFoundException(String message) {
    super(message);
  }
}
