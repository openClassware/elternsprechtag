package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A Slot of a Lehrkraft at a Sprechtag — aggregate root over its {@link Buchung}en.
 *
 * <p>The cut follows the invariant, not the lifecycle: <b>one Slot, at most one active Buchung</b>
 * thereby lies within one consistency boundary and has its guardian in this object. The Termin
 * deliberately does <em>not</em> lie in the Sprechtag although it comes into being from it — a lock
 * over all roughly 600 Termine of a Sprechtag would serialize every Familie making a Buchung (ADR
 * 0003).
 *
 * <p>There is no stored state "vergeben": that is the question whether an active Buchung exists,
 * and it is derived. Only the {@link Availability} is stored — the intention of the Organizer to
 * offer this Slot or not.
 *
 * <p>Sprechtag and Lehrkraft stand in it as {@link SprechtagId} and {@link LehrkraftId}; there is
 * no object navigation across an aggregate boundary.
 */
public final class Termin extends AggregateRoot {

  private final TerminId id;
  private final SprechtagId sprechtag;
  private final LehrkraftId lehrkraft;
  private final TimeRange timeRange;
  private final List<Buchung> buchungen;
  private Availability availability;

  /**
   * The state of the optimistic locking at the root as it was loaded. {@code 0} means "never saved
   * yet". The aggregate does not count up itself — the persistence adapter does that; the value
   * only stands here so that it goes along when saving (ADR 0004, ADR 0005).
   */
  private final long version;

  private Termin(
      TerminId id,
      SprechtagId sprechtag,
      LehrkraftId lehrkraft,
      TimeRange timeRange,
      Availability availability,
      long version,
      List<Buchung> buchungen) {
    this.id = Objects.requireNonNull(id, "id");
    this.sprechtag = Objects.requireNonNull(sprechtag, "sprechtag");
    this.lehrkraft = Objects.requireNonNull(lehrkraft, "lehrkraft");
    this.timeRange = Objects.requireNonNull(timeRange, "timeRange");
    this.availability = Objects.requireNonNull(availability, "availability");
    this.version = version;
    this.buchungen = new ArrayList<>(buchungen);
  }

  /** A freshly created, offered Slot without a Buchung. */
  public static Termin create(SprechtagId sprechtag, LehrkraftId lehrkraft, TimeRange timeRange) {
    return new Termin(
        TerminId.generate(),
        sprechtag,
        lehrkraft,
        timeRange,
        Availability.VERFUEGBAR,
        0L,
        List.of());
  }

  /**
   * Puts a stored Termin back together unchanged — for the persistence adapter. Checks no
   * invariants and raises no domain event.
   */
  public static Termin reconstitute(
      TerminId id,
      SprechtagId sprechtag,
      LehrkraftId lehrkraft,
      TimeRange timeRange,
      Availability availability,
      long version,
      List<Buchung> buchungen) {
    return new Termin(id, sprechtag, lehrkraft, timeRange, availability, version, buchungen);
  }

  /**
   * Promises this Slot to the Familie and raises {@link BuchungCreated}.
   *
   * <p>Here lies the core rule: a Slot with an active Buchung is vergeben ({@link
   * TerminVergebenException}), an entfallender Slot is not gebucht ({@link
   * TerminEntfallenException}), and the Buchungsziel must name the same Lehrkraft as the Termin
   * ({@link ForeignLehrkraftException}). The check happens when writing, not when displaying —
   * between "frei" in the view and the submit lies any amount of time.
   *
   * <p>A stornierte Buchung stays and releases the Slot; over time a Termin therefore carries
   * several Buchungen, but at most one active one.
   *
   * @param notiz may be {@code null}
   * @return the id of the new Buchung — it is fixed immediately because the domain assigns its ids
   *     itself
   */
  public BuchungId buchen(
      Familie familie, Buchungsziel buchungsziel, Notiz notiz, LocalDateTime now) {
    Objects.requireNonNull(buchungsziel, "buchungsziel");
    if (availability == Availability.ENTFAELLT) {
      throw new TerminEntfallenException("This Termin is entfallen: " + timeRange.start());
    }
    if (activeBuchung().isPresent()) {
      throw new TerminVergebenException("Termin is already vergeben: " + timeRange.start());
    }
    if (!lehrkraft.equals(buchungsziel.lehrkraft())) {
      throw new ForeignLehrkraftException(
          "Termin and Buchungsziel belong to different Lehrkräfte.");
    }
    BuchungId buchungId = BuchungId.generate();
    buchungen.add(Buchung.zugesagt(buchungId, now, familie, buchungsziel, notiz));
    raise(new BuchungCreated(id, buchungId));
    return buchungId;
  }

  /**
   * Takes a Zusage back and raises {@link BuchungStorniert}. An already stornierte Buchung stays as
   * it is and raises nothing — three times stornieren does not send something three times.
   *
   * @throws BuchungNotFoundException if the Buchung does not belong to this Termin
   */
  public void stornieren(BuchungId buchungId) {
    Buchung buchung =
        buchungen.stream()
            .filter(candidate -> candidate.id().equals(buchungId))
            .findFirst()
            .orElseThrow(
                () ->
                    new BuchungNotFoundException(
                        "Buchung does not belong to this Termin: " + buchungId.value()));
    if (buchung.stornieren()) {
      raise(new BuchungStorniert(id, buchungId));
    }
  }

  /**
   * Marks the Erinnerung of a Buchung as sent and raises {@link BuchungReminded} — for the
   * Erinnerung scheduler (Issue #107). Returns whether that changed anything: {@code false} for a
   * Buchung that has already had its Erinnerung or has been storniert in the meantime, without an
   * error and without raising anything — the scheduler then simply goes on to the next one.
   *
   * @throws BuchungNotFoundException if the Buchung does not belong to this Termin
   */
  public boolean remindBuchung(BuchungId buchungId, LocalDateTime now) {
    Buchung buchung =
        buchungen.stream()
            .filter(candidate -> candidate.id().equals(buchungId))
            .findFirst()
            .orElseThrow(
                () ->
                    new BuchungNotFoundException(
                        "Buchung does not belong to this Termin: " + buchungId.value()));
    if (!buchung.remind(now)) {
      return false;
    }
    raise(new BuchungReminded(id, buchungId));
    return true;
  }

  /**
   * Takes the Slot off the offer and carries out the Storno of an active Buchung hanging on it —
   * the intention of the Organizer, no consequence of a Buchung (bulk action "Lehrkraft fällt aus",
   * Issue #156).
   *
   * <p>"An entfallener Termin no longer has an active Buchung" is an aggregate invariant, no use
   * case choreography — the cascade therefore lies here, in one operation, within this one
   * aggregate. An active Buchung raises its own {@link BuchungStorniert} in doing so.
   *
   * <p>An already entfallener Termin returns {@code false} and raises nothing — marking it
   * entfallen three times does not send something three times. Same pattern as {@link #stornieren}
   * and {@link #remindBuchung}.
   *
   * @return whether that changed anything
   */
  public boolean markEntfallen() {
    if (availability == Availability.ENTFAELLT) {
      return false;
    }
    Optional<Buchung> activeBuchung = activeBuchung();
    if (activeBuchung.isPresent() && activeBuchung.get().stornieren()) {
      raise(new BuchungStorniert(id, activeBuchung.get().id()));
    }
    availability = Availability.ENTFAELLT;
    raise(new TerminEntfallen(id));
    return true;
  }

  /**
   * Replaces the Familie of every Buchung of this Slot with a Pseudonym of the run and empties
   * their Notiz — for the Anonymisierung run after expiry of the {@link Aufbewahrungsfrist} (Issue
   * #126).
   *
   * <p>All Buchungen, including stornierte: they are just as personal. Status, availability and
   * occupancy stay unchanged — the utilization is the knowledge from which the next Sprechtag is
   * planned. No domain event: there is nobody left to whom anything would have to be communicated.
   *
   * @return whether the Slot carried Buchungen at all
   */
  public boolean anonymisieren(Pseudonymization pseudonyme, LocalDateTime now) {
    Objects.requireNonNull(pseudonyme, "pseudonyme");
    for (Buchung buchung : buchungen) {
      buchung.anonymisieren(pseudonyme.nextFamilie(), now);
    }
    return !buchungen.isEmpty();
  }

  /**
   * Brings the Anonymisierung forward for a single Buchung — the deletion request of a Familie
   * (Issue #129). The same effect as the run after expiry of the Aufbewahrungsfrist: the Familie
   * gives way to a Pseudonym, the Notiz is dropped, status and occupancy stay. No domain event.
   *
   * <p>Whether the Sprechtag is still running the Termin does not know; the answer comes in as a
   * parameter, the decision is made here. A Zusage that still holds at a veröffentlichter Sprechtag
   * stays untouched ({@link BuchungStillActiveException}) — without a Storno a ghost Termin would
   * remain.
   *
   * @param sprechtagVeroeffentlicht whether the Sprechtag of this Termin is currently
   *     veröffentlicht
   * @return whether anything changed; {@code false} for a Buchung whose Angaben have already been
   *     dropped — a second click from an old tab is no error
   * @throws BuchungNotFoundException if the Buchung does not belong to this Termin
   */
  public boolean angabenEntfernen(
      BuchungId buchungId,
      Pseudonymization pseudonyme,
      LocalDateTime now,
      boolean sprechtagVeroeffentlicht) {
    Objects.requireNonNull(pseudonyme, "pseudonyme");
    Buchung buchung = buchung(buchungId);
    if (buchung.isAnonymisiert()) {
      return false;
    }
    if (buchung.isActive() && sprechtagVeroeffentlicht) {
      throw new BuchungStillActiveException(
          "The Buchung still holds; before the Sprechtag it is storniert: " + buchungId.value());
    }
    buchung.anonymisieren(pseudonyme.nextFamilie(), now);
    return true;
  }

  private Buchung buchung(BuchungId buchungId) {
    return buchungen.stream()
        .filter(candidate -> candidate.id().equals(buchungId))
        .findFirst()
        .orElseThrow(
            () ->
                new BuchungNotFoundException(
                    "Buchung does not belong to this Termin: " + buchungId.value()));
  }

  /** Offered and without an active Buchung. Derived, not stored. */
  public boolean isBuchbar() {
    return availability == Availability.VERFUEGBAR && activeBuchung().isEmpty();
  }

  /** The at most one active Buchung of this Slot. */
  public Optional<Buchung> activeBuchung() {
    return buchungen.stream().filter(Buchung::isActive).findFirst();
  }

  public TerminId id() {
    return id;
  }

  public SprechtagId sprechtag() {
    return sprechtag;
  }

  public LehrkraftId lehrkraft() {
    return lehrkraft;
  }

  public TimeRange timeRange() {
    return timeRange;
  }

  public Availability availability() {
    return availability;
  }

  public long version() {
    return version;
  }

  /**
   * All Buchungen of this Slot, active and stornierte, in the order in which they came into being.
   */
  public List<Buchung> buchungen() {
    return List.copyOf(buchungen);
  }
}
