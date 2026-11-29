package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The Slot has been taken off the offer by the Organizer ({@link Availability#ENTFAELLT}).
 * Deliberately not the same case as "vergeben": here nobody will be able to make a Buchung later
 * either.
 */
public class TerminEntfallenException extends RuntimeException {

  public TerminEntfallenException(String message) {
    super(message);
  }
}
