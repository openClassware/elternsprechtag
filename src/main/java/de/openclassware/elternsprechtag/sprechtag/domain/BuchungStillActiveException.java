package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The Angaben of a Zusage that still holds at a running Sprechtag are to be dropped (Issue #129).
 *
 * <p>That would leave a ghost Termin behind: the Lehrkraft expects "Eltern-3f9a-001", nobody comes,
 * and no other Familie gets the Slot either. Before the Sprechtag a deletion request is therefore a
 * Storno with entfernte Angaben — first stornieren, then entfernen.
 */
public class BuchungStillActiveException extends RuntimeException {

  public BuchungStillActiveException(String message) {
    super(message);
  }
}
