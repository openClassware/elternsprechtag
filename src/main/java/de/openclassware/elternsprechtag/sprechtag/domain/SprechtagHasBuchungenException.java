package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Signals the attempt to take a Sprechtag back to Entwurf although a Buchung has already been made.
 *
 * <p>The way back deletes the created Termine — with Buchungen on them that would be a silent loss
 * of data, and the affected Familien would never learn of it. Whoever can no longer hold a
 * Sprechtag with Buchungen has to absagen it: that way sends Benachrichtigungen (`ABDECKUNG.md`
 * line 92).
 */
public class SprechtagHasBuchungenException extends RuntimeException {

  public SprechtagHasBuchungenException(String message) {
    super(message);
  }
}
