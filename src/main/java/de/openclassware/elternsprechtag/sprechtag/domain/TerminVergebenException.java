package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * A Slot that was wished for is not (or no longer) to be had — it already carries an active
 * Buchung, or two Eltern made a Buchung on it at the same time and the optimistic locking at the
 * root has decided.
 *
 * <p>To the domain both are the same case and look the same to the Eltern. Read models may be
 * outdated; that the Termin itself checks at the Buchen and otherwise throws this exception is the
 * supporting mechanism — not how current the display is (ADR 0003).
 */
public class TerminVergebenException extends RuntimeException {

  public TerminVergebenException(String message) {
    super(message);
  }
}
