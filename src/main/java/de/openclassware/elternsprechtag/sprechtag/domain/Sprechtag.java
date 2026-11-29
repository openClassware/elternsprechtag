package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A Sprechtag — aggregate root over its lifecycle and its Rahmen.
 *
 * <p>The Termine do <em>not</em> belong to it, although they come into being here: a lock over all
 * roughly 600 Termine of a Sprechtag would serialize every Familie making a Buchung, therefore
 * {@link Termin} is a root of its own (ADR 0003). The Sprechtag only calculates which Slots there
 * are; producing them is done by the use case that creates the Termine.
 *
 * <p>The supporting invariant is the <b>freezing of the Rahmen</b>: date, Zeitfenster, Slotdauer
 * and list of Klassen are immutable from {@link SprechtagStatus#VEROEFFENTLICHT} on, because the
 * Termine were calculated from exactly these. Title, location, notice text and Schulkontakt stay
 * changeable — they describe the Sprechtag, they do not determine it.
 *
 * <p>The <b>Access-Token</b> comes into being with the Entwurf and never changes: a link once
 * distributed stays valid as long as the Sprechtag exists. A newly rolled token would let all
 * distributed links lead nowhere without the Eltern learning why (`ABDECKUNG.md`, #117).
 *
 * <p>The Klassen stand in it as {@link KlasseId}; the Klasse itself belongs to the
 * Schulorganisation.
 */
public final class Sprechtag extends AggregateRoot {

  private final SprechtagId id;

  /**
   * The state of the optimistic locking as it was loaded. {@code 0} means "never saved yet". The
   * aggregate does not count up itself — the persistence adapter does that (ADR 0004).
   */
  private final long version;

  private String title;
  private String location;
  private String description;
  private Schulkontakt schulkontakt;
  private final AccessToken accessToken;

  private LocalDate date;
  private Zeitfenster zeitfenster;
  private Slotdauer slotdauer;
  private final List<KlasseId> klassen;

  private SprechtagStatus status;
  private ErinnerungLeadTime erinnerungLeadTime;
  private Anmeldefrist anmeldefrist;

  /** When the Buchungen of this Sprechtag were anonymisiert; {@code null} means: not yet. */
  private LocalDateTime anonymisiertAm;

  private Sprechtag(
      SprechtagId id,
      long version,
      String title,
      String location,
      String description,
      Schulkontakt schulkontakt,
      AccessToken accessToken,
      LocalDate date,
      Zeitfenster zeitfenster,
      Slotdauer slotdauer,
      List<KlasseId> klassen,
      SprechtagStatus status,
      ErinnerungLeadTime erinnerungLeadTime,
      Anmeldefrist anmeldefrist,
      LocalDateTime anonymisiertAm) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.title = requiredTitle(title);
    this.location = location;
    this.description = description;
    this.schulkontakt = Objects.requireNonNull(schulkontakt, "schulkontakt");
    this.accessToken = Objects.requireNonNull(accessToken, "accessToken");
    this.date = Objects.requireNonNull(date, "date");
    this.zeitfenster = Objects.requireNonNull(zeitfenster, "zeitfenster");
    this.slotdauer = Objects.requireNonNull(slotdauer, "slotdauer");
    this.klassen = new ArrayList<>(Objects.requireNonNull(klassen, "klassen"));
    this.status = Objects.requireNonNull(status, "status");
    this.erinnerungLeadTime = Objects.requireNonNull(erinnerungLeadTime, "erinnerungLeadTime");
    this.anmeldefrist = Objects.requireNonNull(anmeldefrist, "anmeldefrist");
    this.anonymisiertAm = anonymisiertAm;
  }

  /**
   * A fresh Entwurf. A Sprechtag only comes into being this way — every one starts as an Entwurf,
   * with its own Access-Token.
   */
  public static Sprechtag createEntwurf(
      String title,
      String location,
      String description,
      Schulkontakt schulkontakt,
      LocalDate date,
      Zeitfenster zeitfenster,
      Slotdauer slotdauer,
      List<KlasseId> klassen,
      ErinnerungLeadTime erinnerungLeadTime,
      Anmeldefrist anmeldefrist) {
    return new Sprechtag(
        SprechtagId.generate(),
        0L,
        title,
        location,
        description,
        schulkontakt,
        AccessToken.generate(),
        date,
        zeitfenster,
        slotdauer,
        klassen,
        SprechtagStatus.ENTWURF,
        erinnerungLeadTime,
        anmeldefrist,
        null);
  }

  /**
   * Puts a stored Sprechtag back together unchanged — for the persistence adapter. Checks no
   * transitions and raises no domain event.
   *
   * @param anonymisiertAm may be {@code null} — then it has not been anonymisiert yet
   */
  public static Sprechtag reconstitute(
      SprechtagId id,
      long version,
      String title,
      String location,
      String description,
      Schulkontakt schulkontakt,
      AccessToken accessToken,
      LocalDate date,
      Zeitfenster zeitfenster,
      Slotdauer slotdauer,
      List<KlasseId> klassen,
      SprechtagStatus status,
      ErinnerungLeadTime erinnerungLeadTime,
      Anmeldefrist anmeldefrist,
      LocalDateTime anonymisiertAm) {
    return new Sprechtag(
        id,
        version,
        title,
        location,
        description,
        schulkontakt,
        accessToken,
        date,
        zeitfenster,
        slotdauer,
        klassen,
        status,
        erinnerungLeadTime,
        anmeldefrist,
        anonymisiertAm);
  }

  /**
   * Changes what describes the Sprechtag. Stays allowed after the Veröffentlichen (`ABDECKUNG.md`
   * line 90) — a corrected room or an added notice reaches the Eltern through the same link. The
   * Access-Token deliberately does not go along — it never changes (#117).
   *
   * @throws StatusTransitionException on an abgesagter or abgeschlossener Sprechtag
   */
  public void changeDetails(
      String title, String location, String description, Schulkontakt schulkontakt) {
    requireOpen("be edited");
    this.title = requiredTitle(title);
    this.location = location;
    this.description = description;
    this.schulkontakt = Objects.requireNonNull(schulkontakt, "schulkontakt");
  }

  /**
   * Changes the lead time of the Erinnerung. Not part of the Rahmen — it moves no Termin and makes
   * no Buchung invalid — and therefore stays changeable after the Veröffentlichen (ADR 0006). A
   * change only takes effect from the next run of the Erinnerung scheduler (#107).
   *
   * @throws StatusTransitionException on an abgesagter or abgeschlossener Sprechtag
   */
  public void changeErinnerungLeadTime(ErinnerungLeadTime erinnerungLeadTime) {
    requireOpen("change its Erinnerung lead time");
    this.erinnerungLeadTime = Objects.requireNonNull(erinnerungLeadTime, "erinnerungLeadTime");
  }

  /**
   * Changes the Anmeldefrist. Not part of the Rahmen — it creates no Termin and makes no Buchung
   * invalid — and therefore stays changeable after the Veröffentlichen like the lead time of the
   * Erinnerung, expressly also in order to reopen an expired Anmeldefrist (Issue #122).
   *
   * @throws StatusTransitionException on an abgesagter or abgeschlossener Sprechtag
   */
  public void changeAnmeldefrist(Anmeldefrist anmeldefrist) {
    requireOpen("change its Anmeldefrist");
    this.anmeldefrist = Objects.requireNonNull(anmeldefrist, "anmeldefrist");
  }

  /**
   * Whether the Zugangs-Link accepts a Buchung now: veröffentlicht and the {@link
   * #anmeldeschluss()} not reached yet. The one place where this is decided; the Nachtragen by the
   * Organizer deliberately does not ask here, it stays open until the Abschluss.
   *
   * <p>Because the Anmeldeschluss is at the latest the start of the Sprechtag, a Slot that has
   * already started is never selectable through the Zugangs-Link (Issue #118) — a time check per
   * Slot is therefore not needed.
   */
  public boolean acceptsElternBuchungen(LocalDateTime now) {
    return status == SprechtagStatus.VEROEFFENTLICHT && now.isBefore(anmeldeschluss());
  }

  /**
   * The counterpart of {@link #acceptsElternBuchungen} for the veröffentlichter Sprechtag: the
   * {@link #anmeldeschluss()} has been reached (Issue #123). There is deliberately no check of the
   * end time here — it stays that way even after the Sprechtag, until {@link #abschliessenIfPast}
   * sets it abgeschlossen. Entwurf, abgesagt and abgeschlossen are never "Anmeldung beendet".
   */
  public boolean isAnmeldungBeendet(LocalDateTime now) {
    return status == SprechtagStatus.VEROEFFENTLICHT && !now.isBefore(anmeldeschluss());
  }

  /**
   * Defines the Rahmen: date, Zeitfenster, Slotdauer and participating Klassen.
   *
   * <p>Only in the Entwurf. An <em>unchanged</em> call is permitted everywhere — the user interface
   * always sends the whole form when saving, and the freezing is directed against changes, not
   * against submitting the same state again.
   *
   * @throws RahmenFrozenException if something about it is to change after the Veröffentlichen
   */
  public void defineRahmen(
      LocalDate date, Zeitfenster zeitfenster, Slotdauer slotdauer, List<KlasseId> klassen) {
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(zeitfenster, "zeitfenster");
    Objects.requireNonNull(slotdauer, "slotdauer");
    Objects.requireNonNull(klassen, "klassen");
    if (isSameRahmen(date, zeitfenster, slotdauer, klassen)) {
      return;
    }
    requireOpen("change its Rahmen");
    if (status != SprechtagStatus.ENTWURF) {
      throw new RahmenFrozenException(
          "Date, Zeitfenster, Slotdauer and Klassen are fixed from the Veröffentlichen on — the "
              + "Termine came into being from them. Whoever has to change them has to absagen and "
              + "create a new one.");
    }
    this.date = date;
    this.zeitfenster = zeitfenster;
    this.slotdauer = slotdauer;
    this.klassen.clear();
    this.klassen.addAll(klassen);
  }

  private boolean isSameRahmen(
      LocalDate date, Zeitfenster zeitfenster, Slotdauer slotdauer, List<KlasseId> klassen) {
    // To the domain the list of Klassen is a set; its order is recorded nowhere and is therefore no
    // change either.
    return this.date.equals(date)
        && this.zeitfenster.equals(zeitfenster)
        && this.slotdauer.equals(slotdauer)
        && new LinkedHashSet<>(this.klassen).equals(new LinkedHashSet<>(klassen));
  }

  /** Releases the Sprechtag for the Eltern and raises {@link SprechtagVeroeffentlicht}. */
  public void veroeffentlichen() {
    changeStatusTo(SprechtagStatus.VEROEFFENTLICHT);
    raise(new SprechtagVeroeffentlicht(id));
  }

  /**
   * Carries out the Absage of the Sprechtag and raises {@link SprechtagAbgesagt}; the dispatch to
   * the Eltern hangs on it.
   */
  public void absagen() {
    changeStatusTo(SprechtagStatus.ABGESAGT);
    raise(new SprechtagAbgesagt(id));
  }

  /**
   * Sets the Sprechtag abgeschlossen as soon as its end time has passed — the daily job (Issue
   * #124). That is the only way to {@link SprechtagStatus#ABGESCHLOSSEN}: the Abschluss is a fact,
   * not a manual action — and therefore needs no way back either (#166).
   *
   * @param now the point in time the end time is checked against
   * @return whether the Sprechtag was abgeschlossen in doing so
   */
  public boolean abschliessenIfPast(LocalDateTime now) {
    if (status != SprechtagStatus.VEROEFFENTLICHT || !endTime().isBefore(now)) {
      return false;
    }
    changeStatusTo(SprechtagStatus.ABGESCHLOSSEN);
    return true;
  }

  /**
   * Whether the Buchungen of this Sprechtag are to be anonymisiert now (Issue #126): the {@link
   * Aufbewahrungsfrist} has passed, counted from the {@link #endTime()}, and they have not been
   * anonymisiert yet. The status does not count — an abgesagter Sprechtag has carried Buchungen
   * too, and whether the Abschluss run failed to happen once changes nothing about the
   * Aufbewahrungsfrist.
   *
   * <p>The only exception is the Entwurf: it has never carried Buchungen and stays changeable. A
   * remark on it would survive a new date and would later keep the run away from real Buchungen.
   */
  public boolean isAnonymisierungDue(Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    return status != SprechtagStatus.ENTWURF
        && anonymisiertAm == null
        && aufbewahrungsfrist.isExpired(endTime(), now);
  }

  /**
   * Records that the Buchungen of this Sprechtag are anonymisiert. The use case only calls this
   * <em>after</em> it has anonymisiert and saved every Termin — if it aborts before that, the
   * Sprechtag stays due and the next run repeats it.
   *
   * @return whether the remark was set; {@code false} if {@link #isAnonymisierungDue} does not hold
   *     — a point in time already set stays
   */
  public boolean recordAnonymisierung(Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    if (!isAnonymisierungDue(aufbewahrungsfrist, now)) {
      return false;
    }
    anonymisiertAm = now;
    return true;
  }

  /**
   * Takes the Veröffentlichung back — for the Sprechtag that was veröffentlicht too early
   * (`ABDECKUNG.md` line 91). The created Termine thereby lose their basis; removing them is up to
   * the use case.
   *
   * <p>Whether a Buchung was made the Sprechtag does not know — that stands in the Termin
   * aggregates. The answer therefore comes in as a parameter; the aggregate decides on the
   * consequence.
   *
   * @param wasGebucht whether a Buchung was ever made at this Sprechtag — a Buchung storniert in
   *     the meantime counts too: the Benachrichtigung went out all the same
   * @throws SprechtagHasBuchungenException if a Buchung was made; then only the Absage leads on
   */
  public void revertToEntwurf(boolean wasGebucht) {
    if (wasGebucht) {
      throw new SprechtagHasBuchungenException(
          "A Buchung has already been made at this Sprechtag. It can no longer be taken back "
              + "to Entwurf — whoever cannot hold it has to absagen it; then the Eltern learn of "
              + "it.");
    }
    changeStatusTo(SprechtagStatus.ENTWURF);
  }

  /**
   * Checks whether this Sprechtag can be gelöscht — only as an Entwurf (#132). Removing it is done
   * by the use case.
   *
   * <p>It takes no question about Buchungen: Termine only come into being at the Veröffentlichen,
   * and the way back to the Entwurf only succeeds if no Buchung was ever made — it discards the
   * Termine in doing so. So an Entwurf has never carried a Buchung.
   *
   * @throws SprechtagNotLoeschbarException if the Sprechtag is not an Entwurf
   */
  public void requireLoeschbar() {
    if (status != SprechtagStatus.ENTWURF) {
      throw new SprechtagNotLoeschbarException(
          "Only an Entwurf can be gelöscht, this Sprechtag is "
              + status
              + ". Whoever cannot hold a veröffentlichter Sprechtag has to absagen it.");
    }
  }

  /**
   * The time ranges of the conversations as they are created at the Veröffentlichen — one per Slot,
   * chronological. A remaining Slot that no longer fully fits into the Zeitfenster is dropped
   * (`ABDECKUNG.md` line 96).
   *
   * <p>The calculation stands here and not in the use case: it is the actual meaning of date,
   * Zeitfenster and Slotdauer — and the reason why these three are fixed afterwards.
   */
  public List<TimeRange> slots() {
    List<TimeRange> slots = new ArrayList<>();
    int duration = slotdauer.minutes();
    for (LocalTime start = zeitfenster.start();
        !start.plusMinutes(duration).isAfter(zeitfenster.end());
        start = start.plusMinutes(duration)) {
      slots.add(
          new TimeRange(
              LocalDateTime.of(date, start), LocalDateTime.of(date, start.plusMinutes(duration))));
    }
    return slots;
  }

  /**
   * A copy as a fresh Entwurf — same Rahmen and description, its own Access-Token. The token must
   * be new: two Sprechtage at the same link would be one to the Eltern — {@link #createEntwurf}
   * rolls it. The Anmeldefrist goes along unchanged — stored relative to the date, it fits any new
   * one.
   */
  public Sprechtag duplicate() {
    return createEntwurf(
        title,
        location,
        description,
        schulkontakt,
        date,
        zeitfenster,
        slotdauer,
        List.copyOf(klassen),
        erinnerungLeadTime,
        anmeldefrist);
  }

  private void changeStatusTo(SprechtagStatus target) {
    if (!status.allowedTransitions().contains(target)) {
      throw new StatusTransitionException("Invalid status transition: " + status + " -> " + target);
    }
    status = target;
  }

  /** A final state is final: from here on there is neither a change nor a further transition. */
  private void requireOpen(String action) {
    if (status.isFinalState()) {
      throw new StatusTransitionException(
          "A Sprechtag in status " + status + " can no longer " + action + ".");
    }
  }

  private static String requiredTitle(String title) {
    Objects.requireNonNull(title, "title");
    if (title.isBlank()) {
      throw new IllegalArgumentException("A Sprechtag without a title is found in no list");
    }
    return title;
  }

  public SprechtagId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public String title() {
    return title;
  }

  /** May be {@code null}. */
  public String location() {
    return location;
  }

  /** May be {@code null}. */
  public String description() {
    return description;
  }

  public Schulkontakt schulkontakt() {
    return schulkontakt;
  }

  public AccessToken accessToken() {
    return accessToken;
  }

  public LocalDate date() {
    return date;
  }

  public Zeitfenster zeitfenster() {
    return zeitfenster;
  }

  /**
   * The point in time at which the Sprechtag is over: its date at the end time of the Zeitfenster.
   * From here on the daily job sets it abgeschlossen (#124), from here on the Aufbewahrungsfrist
   * runs too (#126).
   */
  public LocalDateTime endTime() {
    return date.atTime(zeitfenster.end());
  }

  public Slotdauer slotdauer() {
    return slotdauer;
  }

  public List<KlasseId> klassen() {
    return List.copyOf(klassen);
  }

  public SprechtagStatus status() {
    return status;
  }

  public ErinnerungLeadTime erinnerungLeadTime() {
    return erinnerungLeadTime;
  }

  public Anmeldefrist anmeldefrist() {
    return anmeldefrist;
  }

  /** When the Buchungen were anonymisiert; empty as long as the Aufbewahrungsfrist runs. */
  public Optional<LocalDateTime> anonymisiertAm() {
    return Optional.ofNullable(anonymisiertAm);
  }

  /**
   * From when on the Zugangs-Link no longer accepts a Buchung — exclusive; see {@link
   * Anmeldefrist#anmeldeschlussFor}.
   */
  public LocalDateTime anmeldeschluss() {
    return anmeldefrist.anmeldeschlussFor(date, zeitfenster.start());
  }
}
