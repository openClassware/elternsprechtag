package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Signals the attempt to löschen a Sprechtag that is not (or no longer) an Entwurf — or that has
 * changed since it was loaded.
 *
 * <p>Löschen cleans up mistakes, it makes no evidence disappear (`ABDECKUNG.md`, Phase 6, #132). A
 * veröffentlichter Sprechtag is abgesagt; an abgesagter or abgeschlossener one anonymisiert itself
 * and stays as utilization.
 */
public class SprechtagNotLoeschbarException extends RuntimeException {

  public SprechtagNotLoeschbarException(String message) {
    super(message);
  }
}
