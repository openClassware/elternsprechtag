package de.openclassware.elternsprechtag.schulorganisation.domain;

import java.util.Objects;

/**
 * The combination <b>Lehrkraft × Klasse × Fach</b> — "Frau Berg teaches Deutsch in the 5a". An
 * aggregate root and, in the Sprechtag context, the target of a Buchung.
 *
 * <p>The three references are held as typed ids, not as objects: a Lehrauftrag can be loaded
 * without loading three further aggregates along with it, and no change to a Lehrkraft accidentally
 * reaches through to its Lehraufträge (ADR 0003).
 *
 * <p>It has no {@code rename} method, and that is no oversight: a Lehrauftrag <em>is</em> its
 * triple. If one of the three references changes, it is a different Lehrauftrag — the old one is
 * stillgelegt, the new one erteilt. Anything else would mean silently turning the assignment
 * "Deutsch in the 5a" into "Mathe in the 7b" while Buchungen point to it.
 *
 * <p><b>Uniqueness per triple</b> is deliberately not an invariant here but a database constraint:
 * it spans all Lehraufträge, and an aggregate that wanted to check it would have to load all of
 * them.
 */
public final class Lehrauftrag implements Aggregate {

  private final LehrauftragId id;

  /** See {@link Lehrkraft#version()}. */
  private final long version;

  private final LehrkraftId lehrkraft;
  private final KlasseId klasse;
  private final FachId fach;
  private boolean stillgelegt;

  private Lehrauftrag(
      LehrauftragId id,
      long version,
      LehrkraftId lehrkraft,
      KlasseId klasse,
      FachId fach,
      boolean stillgelegt) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.lehrkraft = Objects.requireNonNull(lehrkraft, "lehrkraft");
    this.klasse = Objects.requireNonNull(klasse, "klasse");
    this.fach = Objects.requireNonNull(fach, "fach");
    this.stillgelegt = stillgelegt;
  }

  /** A new Lehrauftrag. */
  public static Lehrauftrag erteilen(LehrkraftId lehrkraft, KlasseId klasse, FachId fach) {
    return new Lehrauftrag(LehrauftragId.generate(), 0L, lehrkraft, klasse, fach, false);
  }

  /** Puts a stored Lehrauftrag back together unchanged — for the persistence adapter. */
  public static Lehrauftrag reconstitute(
      LehrauftragId id,
      long version,
      LehrkraftId lehrkraft,
      KlasseId klasse,
      FachId fach,
      boolean stillgelegt) {
    return new Lehrauftrag(id, version, lehrkraft, klasse, fach, stillgelegt);
  }

  /**
   * Takes the Lehrauftrag off the offer. Existing Buchungen stay readable because they have copied
   * their Buchungsziel (#138) — exactly that is the precondition for anything being allowed to be
   * stillgelegt here at all.
   */
  public void stilllegen() {
    this.stillgelegt = true;
  }

  /**
   * The way back out of Stilllegen: the same Lehrauftrag with the same identity is offered again.
   * Called twice: unchanged. Whether Lehrkraft, Klasse and Fach are active and whether the triple
   * is already active again, this aggregate cannot know — that spans four aggregates and is decided
   * by the use case.
   */
  public void reaktivieren() {
    this.stillgelegt = false;
  }

  public LehrauftragId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public LehrkraftId lehrkraft() {
    return lehrkraft;
  }

  public KlasseId klasse() {
    return klasse;
  }

  public FachId fach() {
    return fach;
  }

  public boolean isStillgelegt() {
    return stillgelegt;
  }
}
