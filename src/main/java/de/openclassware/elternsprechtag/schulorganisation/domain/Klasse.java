package de.openclassware.elternsprechtag.schulorganisation.domain;

import static de.openclassware.elternsprechtag.schulorganisation.domain.RequiredText.require;

import java.util.Objects;

/**
 * A Klasse of the school ("10a") — an aggregate root over its name; it carries nothing more.
 *
 * <p>An aggregate with a single field looks like overhead and is right all the same: the Klasse is
 * the anchor where a Sprechtag selects its participants and to which a Lehrauftrag is attached, and
 * with Stilllegen it has a lifecycle of its own. It would be a row without behavior only until the
 * Stammdaten import asks what happens to a Klasse that no longer exists next year.
 *
 * <p>Its Lehraufträge and the Sprechtage it takes part in do not belong to it — both refer here by
 * id.
 */
public final class Klasse implements Aggregate {

  private final KlasseId id;

  /** See {@link Lehrkraft#version()}. */
  private final long version;

  private String name;
  private boolean stillgelegt;

  private Klasse(KlasseId id, long version, String name, boolean stillgelegt) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.name = require(name, "Klasse name");
    this.stillgelegt = stillgelegt;
  }

  /** A new Klasse. */
  public static Klasse create(String name) {
    return new Klasse(KlasseId.generate(), 0L, name, false);
  }

  /** Puts a stored Klasse back together unchanged — for the persistence adapter. */
  public static Klasse reconstitute(KlasseId id, long version, String name, boolean stillgelegt) {
    return new Klasse(id, version, name, stillgelegt);
  }

  /**
   * Rename, not move up: the 5a does <em>not</em> become the 6a in the next school year, because
   * the 5a is then made up of other Schüler. This method corrects a name; the move to the next year
   * is decided by the import, once source system and format are known.
   */
  public void rename(String name) {
    if (stillgelegt) {
      throw new StammdatumStillgelegtException(
          "Stillgelegte Klasse can no longer be changed: " + this.name);
    }
    this.name = require(name, "Klasse name");
  }

  /** See {@link Lehrkraft#stilllegen()}. */
  public void stilllegen() {
    this.stillgelegt = true;
  }

  /**
   * The way back out of Stilllegen: the same Klasse with the same identity takes part again. Called
   * twice: unchanged. Whether another active Klasse has taken the name in the meantime is not
   * decided here but by the database (see {@link DuplicateStammdatumException}).
   */
  public void reaktivieren() {
    this.stillgelegt = false;
  }

  public KlasseId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public String name() {
    return name;
  }

  public boolean isStillgelegt() {
    return stillgelegt;
  }
}
