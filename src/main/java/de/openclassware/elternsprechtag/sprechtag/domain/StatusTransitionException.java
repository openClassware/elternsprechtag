package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Signals a change of status that {@link SprechtagStatus#allowedTransitions()} does not provide —
 * in particular every way out of a final state. An abgesagter Sprechtag cannot be revived through
 * "Speichern" (`ABDECKUNG.md` line 93); the Eltern have already received the Absage.
 */
public class StatusTransitionException extends RuntimeException {

  public StatusTransitionException(String message) {
    super(message);
  }
}
