package de.openclassware.elternsprechtag.schulorganisation.domain;

/**
 * A Stammdatum would carry a value that an <b>active</b> one already carries — "5a" and "5A" are
 * the same Klasse.
 *
 * <p>The uniqueness is no invariant of an aggregate (it spans all of them) but a partial index of
 * the database. The persistence adapter translates its violation into this exception, so that a
 * caller learns <em>which</em> feature collides and does not have to know what a
 * {@code DuplicateKeyException} is.
 */
public class DuplicateStammdatumException extends RuntimeException {

  /** The feature that collides. */
  public enum Merkmal {
    LEHRKRAFT_KUERZEL,
    KLASSE_NAME,
    FACH_NAME,
    FACH_KUERZEL,
    LEHRAUFTRAG
  }

  private final Merkmal merkmal;

  public DuplicateStammdatumException(Merkmal merkmal, String message, Throwable cause) {
    super(message, cause);
    this.merkmal = merkmal;
  }

  public Merkmal merkmal() {
    return merkmal;
  }
}
