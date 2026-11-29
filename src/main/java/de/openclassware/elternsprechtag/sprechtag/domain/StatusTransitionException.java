package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Signalisiert einen Statuswechsel, den {@link SprechtagStatus#allowedTransitions()} nicht
 * hergibt — insbesondere jeden Weg aus einem Endzustand heraus. Ein abgesagter Sprechtag lässt sich
 * nicht über „Speichern" wiederbeleben (`ABDECKUNG.md` Z. 93); die Eltern haben die Absage bereits
 * bekommen.
 */
public class StatusTransitionException extends RuntimeException {

  public StatusTransitionException(String message) {
    super(message);
  }
}
