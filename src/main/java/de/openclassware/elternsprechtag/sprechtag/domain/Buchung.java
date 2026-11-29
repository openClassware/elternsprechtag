package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * A Buchung on a Slot — an <em>inner entity</em> of {@link Termin}, no aggregate of its own (ADR
 * 0003). It is created and changed only through its root; to the outside it is readable.
 *
 * <p>Everything it needs for display it carries itself: {@link Familie} and {@link Buchungsziel}
 * are the state at the time of the Buchung, no reference into foreign Stammdaten.
 */
public final class Buchung {

  private final BuchungId id;
  private final LocalDateTime createdAt;
  private Familie familie;
  private final Buchungsziel buchungsziel;
  private Notiz notiz;
  private BuchungStatus status;

  /**
   * When the Erinnerung was <em>scheduled</em> — set before the dispatch, as protection against a
   * second one. Whether it reached the Familie is not recorded here, but in the {@link Zustellung}
   * of the type {@link MailType#ERINNERUNG} (Issue #110). The name is older than this distinction.
   */
  private LocalDateTime erinnerungSentAt;

  /** When Familie and Notiz gave way to a Pseudonym; {@code null} means: not yet. */
  private LocalDateTime anonymisiertAm;

  private Buchung(
      BuchungId id,
      LocalDateTime createdAt,
      Familie familie,
      Buchungsziel buchungsziel,
      Notiz notiz,
      BuchungStatus status,
      LocalDateTime erinnerungSentAt,
      LocalDateTime anonymisiertAm) {
    this.id = Objects.requireNonNull(id, "id");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.familie = Objects.requireNonNull(familie, "familie");
    this.buchungsziel = Objects.requireNonNull(buchungsziel, "buchungsziel");
    this.status = Objects.requireNonNull(status, "status");
    this.notiz = notiz;
    this.erinnerungSentAt = erinnerungSentAt;
    this.anonymisiertAm = anonymisiertAm;
  }

  /**
   * A freshly zugesagte Buchung. Only for {@link Termin} — the invariant "one Slot, at most one
   * active Buchung" is checked by the root, and it is the only place that can do so.
   *
   * @param notiz may be {@code null}
   */
  static Buchung zugesagt(
      BuchungId id,
      LocalDateTime createdAt,
      Familie familie,
      Buchungsziel buchungsziel,
      Notiz notiz) {
    return new Buchung(
        id, createdAt, familie, buchungsziel, notiz, BuchungStatus.ZUGESAGT, null, null);
  }

  /**
   * Puts a stored Buchung back together unchanged — for the persistence adapter. Checks no
   * invariants: what is in the database has already happened.
   *
   * @param notiz may be {@code null}
   * @param erinnerungSentAt may be {@code null} — then no Erinnerung has been scheduled yet
   * @param anonymisiertAm may be {@code null} — then the Buchung still carries the Angaben of the
   *     Familie
   */
  public static Buchung reconstitute(
      BuchungId id,
      LocalDateTime createdAt,
      Familie familie,
      Buchungsziel buchungsziel,
      Notiz notiz,
      BuchungStatus status,
      LocalDateTime erinnerungSentAt,
      LocalDateTime anonymisiertAm) {
    return new Buchung(
        id, createdAt, familie, buchungsziel, notiz, status, erinnerungSentAt, anonymisiertAm);
  }

  /** Takes the Zusage back; returns whether that changed anything. */
  boolean stornieren() {
    if (status == BuchungStatus.STORNIERT) {
      return false;
    }
    status = BuchungStatus.STORNIERT;
    return true;
  }

  /**
   * Schedules the Erinnerung; returns whether that changed anything. Only for {@link Termin} — it
   * is the only place that changes a Buchung. Sending happens only after the commit; the outcome is
   * recorded by the {@link Zustellung}.
   *
   * <p>No dispatch for a Buchung that has already had its Erinnerung or is storniert (Issue #107,
   * `ABDECKUNG.md` line 250): both report {@code false} without touching the timestamp.
   */
  boolean remind(LocalDateTime now) {
    if (status != BuchungStatus.ZUGESAGT || erinnerungSentAt != null) {
      return false;
    }
    erinnerungSentAt = Objects.requireNonNull(now, "now");
    return true;
  }

  /**
   * Replaces the Familie with a Pseudonym and empties the Notiz — after expiry of the
   * Aufbewahrungsfrist (Issue #126) or brought forward at the request of the Familie (#129). Only
   * for {@link Termin}. Status, Buchungsziel and timestamps stay — they are the utilization, not
   * the person.
   *
   * <p>A second call only overwrites the Pseudonym once more; the remark {@code anonymisiertAm}
   * keeps the first point in time — that is when the Angaben were dropped.
   */
  void anonymisieren(Familie replacement, LocalDateTime now) {
    familie = Objects.requireNonNull(replacement, "replacement");
    notiz = null;
    if (anonymisiertAm == null) {
      anonymisiertAm = Objects.requireNonNull(now, "now");
    }
  }

  /** Whether the Angaben of the Familie have already given way to a Pseudonym. */
  public boolean isAnonymisiert() {
    return anonymisiertAm != null;
  }

  public boolean isActive() {
    return status == BuchungStatus.ZUGESAGT;
  }

  public BuchungId id() {
    return id;
  }

  public LocalDateTime createdAt() {
    return createdAt;
  }

  public Familie familie() {
    return familie;
  }

  public Buchungsziel buchungsziel() {
    return buchungsziel;
  }

  public Optional<Notiz> notiz() {
    return Optional.ofNullable(notiz);
  }

  public BuchungStatus status() {
    return status;
  }

  public Optional<LocalDateTime> erinnerungSentAt() {
    return Optional.ofNullable(erinnerungSentAt);
  }

  public Optional<LocalDateTime> anonymisiertAm() {
    return Optional.ofNullable(anonymisiertAm);
  }
}
