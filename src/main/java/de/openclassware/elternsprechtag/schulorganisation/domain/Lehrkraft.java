package de.openclassware.elternsprechtag.schulorganisation.domain;

import static de.openclassware.elternsprechtag.schulorganisation.domain.RequiredText.require;

import java.util.Objects;

/**
 * The person one talks to at the Sprechtag — an aggregate root over their name and their Kürzel.
 *
 * <p>They are a Stammdatum, not a user: Lehrkräfte have no login, and this aggregate therefore
 * carries nothing that looks like an account (see "Auth" in {@code CLAUDE.md}).
 *
 * <p>Their Lehraufträge do not belong here. A {@link Lehrauftrag} is a root of its own and refers
 * here by {@link LehrkraftId} — the Lehrkraft does not know them (ADR 0003). That is not just a
 * formality: the later Stammdaten import changes names and Lehraufträge independently of each
 * other.
 */
public final class Lehrkraft implements Aggregate {

  private final LehrkraftId id;

  /**
   * The state of the optimistic lock as it was loaded. {@code 0} means "never saved yet". The
   * aggregate does not count up itself — the persistence adapter does that (ADR 0004).
   */
  private final long version;

  private String firstName;
  private String lastName;
  private String kuerzel;
  private boolean stillgelegt;

  private Lehrkraft(
      LehrkraftId id,
      long version,
      String firstName,
      String lastName,
      String kuerzel,
      boolean stillgelegt) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.firstName = require(firstName, "First name");
    this.lastName = require(lastName, "Last name");
    this.kuerzel = require(kuerzel, "Kürzel");
    this.stillgelegt = stillgelegt;
  }

  /** A new Lehrkraft. */
  public static Lehrkraft create(String firstName, String lastName, String kuerzel) {
    return new Lehrkraft(LehrkraftId.generate(), 0L, firstName, lastName, kuerzel, false);
  }

  /**
   * Puts a stored Lehrkraft back together unchanged — for the persistence adapter. Checks no
   * transitions: a stillgelegte Lehrkraft must be able to come back, otherwise no old Auswertung
   * could be read any more.
   */
  public static Lehrkraft reconstitute(
      LehrkraftId id,
      long version,
      String firstName,
      String lastName,
      String kuerzel,
      boolean stillgelegt) {
    return new Lehrkraft(id, version, firstName, lastName, kuerzel, stillgelegt);
  }

  /** Correct names and Kürzel — marriage, typo, a new Kürzel after a collision. */
  public void rename(String firstName, String lastName, String kuerzel) {
    if (stillgelegt) {
      throw new StammdatumStillgelegtException(
          "Stillgelegte Lehrkraft can no longer be changed: " + this.kuerzel);
    }
    this.firstName = require(firstName, "First name");
    this.lastName = require(lastName, "Last name");
    this.kuerzel = require(kuerzel, "Kürzel");
  }

  /**
   * Takes the Lehrkraft out of current operation without deleting them. Stilllegen twice is no
   * error — the later import may repeat the same matching without anything blowing up.
   */
  public void stilllegen() {
    this.stillgelegt = true;
  }

  /**
   * The way back out of Stilllegen: the same Lehrkraft with the same identity. Their Lehraufträge
   * were never stillgelegt with them, so they are offered again. Called twice: unchanged. Whether
   * an active Lehrkraft has taken the Kürzel in the meantime is decided by the database (see
   * {@link DuplicateStammdatumException}).
   */
  public void reaktivieren() {
    this.stillgelegt = false;
  }

  public LehrkraftId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public String firstName() {
    return firstName;
  }

  public String lastName() {
    return lastName;
  }

  public String kuerzel() {
    return kuerzel;
  }

  public boolean isStillgelegt() {
    return stillgelegt;
  }

  /** What the user interface calls the Lehrkraft. */
  public String displayName() {
    return firstName + " " + lastName;
  }
}
