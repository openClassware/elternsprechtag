package de.openclassware.elternsprechtag.schulorganisation.domain;

/**
 * A stillgelegtes Stammdatum is no longer changed.
 *
 * <p>Stilllegen is the counterpart to Löschen: the record stays, because older Buchungen and
 * Auswertungen bear witness to it, but it takes part in nothing new any more. If it could still be
 * renamed afterwards, it would be unclear which state an Auswertung actually shows — and the later
 * import would get a way to revive stillgelegte records unnoticed.
 */
public class StammdatumStillgelegtException extends RuntimeException {

  public StammdatumStillgelegtException(String message) {
    super(message);
  }
}
