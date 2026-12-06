package de.openclassware.elternsprechtag.schulorganisation.domain;

import static de.openclassware.elternsprechtag.schulorganisation.domain.RequiredText.require;

import java.util.Objects;

/**
 * A school subject (name and Kürzel) — an aggregate root, relevant to the domain only as part of a
 * {@link Lehrauftrag}.
 *
 * <p>Still a root of its own and not a value object of the Lehrauftrag: a Fach is renamed and
 * stillgelegt without any Lehrauftrag knowing about it, and it outlives every single one of them.
 */
public final class Fach implements Aggregate {

  private final FachId id;

  /** See {@link Lehrkraft#version()}. */
  private final long version;

  private String name;
  private String kuerzel;
  private boolean stillgelegt;

  private Fach(FachId id, long version, String name, String kuerzel, boolean stillgelegt) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.name = require(name, "Fach name");
    this.kuerzel = require(kuerzel, "Fach Kürzel");
    this.stillgelegt = stillgelegt;
  }

  /** A new Fach. */
  public static Fach create(String name, String kuerzel) {
    return new Fach(FachId.generate(), 0L, name, kuerzel, false);
  }

  /** Puts a stored Fach back together unchanged — for the persistence adapter. */
  public static Fach reconstitute(
      FachId id, long version, String name, String kuerzel, boolean stillgelegt) {
    return new Fach(id, version, name, kuerzel, stillgelegt);
  }

  public void rename(String name, String kuerzel) {
    if (stillgelegt) {
      throw new StammdatumStillgelegtException(
          "Stillgelegtes Fach can no longer be changed: " + this.name);
    }
    this.name = require(name, "Fach name");
    this.kuerzel = require(kuerzel, "Fach Kürzel");
  }

  /** See {@link Lehrkraft#stilllegen()}. */
  public void stilllegen() {
    this.stillgelegt = true;
  }

  /**
   * The way back out of Stilllegen: the same Fach with the same identity takes part again. Its
   * Lehraufträge were never stillgelegt with it, so they are offered again. Called twice:
   * unchanged. Whether an active Fach has taken name or Kürzel in the meantime is decided by the
   * database (see {@link DuplicateStammdatumException}).
   */
  public void reaktivieren() {
    this.stillgelegt = false;
  }

  public FachId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public String name() {
    return name;
  }

  public String kuerzel() {
    return kuerzel;
  }

  public boolean isStillgelegt() {
    return stillgelegt;
  }
}
