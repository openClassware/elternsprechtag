package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Ein Slot einer Lehrkraft an einem Sprechtag — Aggregat-Wurzel über ihre {@link Buchung}en.
 *
 * <p>Der Schnitt folgt der Invariante, nicht dem Lebenszyklus: <b>ein Slot, höchstens eine aktive
 * Buchung</b> liegt damit innerhalb einer Konsistenzgrenze und hat in diesem Objekt seinen Hüter.
 * Der Termin liegt bewusst <em>nicht</em> im Sprechtag, obwohl er daraus entsteht — ein Lock über
 * alle rund 600 Termine eines Sprechtags würde jede buchende Familie serialisieren (ADR 0003).
 *
 * <p>Es gibt keinen gespeicherten Zustand „belegt": Das ist die Frage, ob eine aktive Buchung
 * existiert, und wird abgeleitet. Gespeichert ist nur die {@link Availability} — die Absicht des
 * Organizers, diesen Slot anzubieten oder nicht.
 *
 * <p>Sprechtag und Lehrkraft stehen als {@link SprechtagId} bzw. {@link LehrkraftId} darin; es gibt
 * keine Objektnavigation über eine Aggregat-Grenze.
 */
public final class Termin extends AggregateRoot {

  private final TerminId id;
  private final SprechtagId sprechtag;
  private final LehrkraftId lehrkraft;
  private final TimeRange timeRange;
  private final List<Buchung> buchungen;
  private Availability availability;

  /**
   * Der Stand des optimistischen Sperrens am Root, wie er geladen wurde. {@code 0} heißt „noch nie
   * gespeichert". Das Aggregat zählt nicht selbst hoch — das tut der Persistenz-Adapter; hier steht
   * der Wert nur, damit er beim Speichern mitgeht (ADR 0004, ADR 0005).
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
    this.timeRange = Objects.requireNonNull(timeRange, "zeitraum");
    this.availability = Objects.requireNonNull(availability, "verfuegbarkeit");
    this.version = version;
    this.buchungen = new ArrayList<>(buchungen);
  }

  /** Ein frisch materialisierter, angebotener Slot ohne Buchung. */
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
   * Setzt einen gespeicherten Termin unverändert wieder zusammen — für den Persistenz-Adapter.
   * Prüft keine Invarianten und meldet kein Ereignis.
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
   * Sagt diesen Slot der Familie zu und meldet {@link BuchungCreated}.
   *
   * <p>Hier liegt die Kernregel: Ein Slot mit aktiver Buchung ist vergeben
   * ({@link TerminVergebenException}), ein entfallender Slot wird nicht gebucht
   * ({@link TerminEntfallenException}), und das Ziel muss dieselbe Lehrkraft nennen wie der Termin
   * ({@link ForeignLehrkraftException}). Geprüft wird beim Schreiben, nicht beim Anzeigen — zwischen
   * „frei" in der Ansicht und dem Submit liegt beliebig viel Zeit.
   *
   * <p>Eine stornierte Buchung bleibt liegen und gibt den Slot frei; über die Zeit trägt ein Termin
   * deshalb mehrere Buchungen, aber höchstens eine aktive.
   *
   * @param notiz darf {@code null} sein
   * @return die Id der neuen Buchung — sie steht sofort fest, weil die Domäne ihre Ids selbst
   *     vergibt
   */
  public BuchungId buchen(
      Familie familie, Buchungsziel buchungsziel, Notiz notiz, LocalDateTime now) {
    Objects.requireNonNull(buchungsziel, "ziel");
    if (availability == Availability.ENTFAELLT) {
      throw new TerminEntfallenException("Dieser Termin entfällt: " + timeRange.start());
    }
    if (activeBuchung().isPresent()) {
      throw new TerminVergebenException("Termin ist bereits vergeben: " + timeRange.start());
    }
    if (!lehrkraft.equals(buchungsziel.lehrkraft())) {
      throw new ForeignLehrkraftException(
          "Termin und Buchungsziel gehören zu unterschiedlichen Lehrkräften.");
    }
    BuchungId buchungId = BuchungId.generate();
    buchungen.add(Buchung.zugesagt(buchungId, now, familie, buchungsziel, notiz));
    raise(new BuchungCreated(id, buchungId));
    return buchungId;
  }

  /**
   * Nimmt eine Zusage zurück und meldet {@link BuchungStorniert}. Eine bereits stornierte Buchung
   * bleibt wie sie ist und meldet nichts — dreimal stornieren verschickt nicht dreimal etwas.
   *
   * @throws BuchungNotFoundException wenn die Buchung nicht zu diesem Termin gehört
   */
  public void stornieren(BuchungId buchungId) {
    Buchung buchung =
        buchungen.stream()
            .filter(candidate -> candidate.id().equals(buchungId))
            .findFirst()
            .orElseThrow(
                () ->
                    new BuchungNotFoundException(
                        "Buchung gehört nicht zu diesem Termin: " + buchungId.value()));
    if (buchung.stornieren()) {
      raise(new BuchungStorniert(id, buchungId));
    }
  }

  /**
   * Markiert die Erinnerung einer Buchung als versendet und meldet {@link BuchungReminded} — für
   * den Erinnerungs-Scheduler (Issue #107). Gibt zurück, ob sich dadurch etwas geändert hat:
   * {@code false} bei einer bereits erinnerten oder einer inzwischen stornierten Buchung, ohne
   * Fehler und ohne Meldung — der Scheduler geht dann einfach zur nächsten über.
   *
   * @throws BuchungNotFoundException wenn die Buchung nicht zu diesem Termin gehört
   */
  public boolean remindBuchung(BuchungId buchungId, LocalDateTime now) {
    Buchung buchung =
        buchungen.stream()
            .filter(candidate -> candidate.id().equals(buchungId))
            .findFirst()
            .orElseThrow(
                () ->
                    new BuchungNotFoundException(
                        "Buchung gehört nicht zu diesem Termin: " + buchungId.value()));
    if (!buchung.remind(now)) {
      return false;
    }
    raise(new BuchungReminded(id, buchungId));
    return true;
  }

  /**
   * Nimmt den Slot aus dem Angebot und storniert eine daran hängende aktive Buchung mit — Absicht
   * des Organizers, keine Folge einer Buchung (Sammelaktion „Lehrkraft fällt aus", Issue #156).
   *
   * <p>„Ein entfallender Termin hat keine aktive Buchung mehr" ist eine Aggregat-Invariante, keine
   * Use-Case-Choreografie — die Kaskade liegt deshalb hier, in einer Operation, innerhalb dieses
   * einen Aggregats. Eine aktive Buchung meldet dabei ihr eigenes {@link BuchungStorniert}.
   *
   * <p>Ein bereits entfallener Termin liefert {@code false} und meldet nichts — dreimal entfallen
   * lassen verschickt nicht dreimal etwas. Gleiches Muster wie {@link #stornieren} und
   * {@link #remindBuchung}.
   *
   * @return ob sich dadurch etwas geändert hat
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
   * Ersetzt die Familie jeder Buchung dieses Slots durch ein Pseudonym des Laufs und leert ihre
   * Notiz — für den Anonymisierungs-Lauf nach Ablauf der {@link Aufbewahrungsfrist} (Issue #126).
   *
   * <p>Alle Buchungen, auch stornierte: Personenbezogen sind sie genauso. Status, Verfügbarkeit und
   * Belegung bleiben unverändert — die Auslastung ist das Wissen, aus dem der nächste Sprechtag
   * geplant wird. Kein Ereignis: Es gibt niemanden mehr, dem etwas mitzuteilen wäre.
   *
   * @return ob der Slot überhaupt Buchungen trug
   */
  public boolean anonymisieren(Pseudonymization pseudonyme, LocalDateTime now) {
    Objects.requireNonNull(pseudonyme, "pseudonyme");
    for (Buchung buchung : buchungen) {
      buchung.anonymisieren(pseudonyme.nextFamilie(), now);
    }
    return !buchungen.isEmpty();
  }

  /**
   * Zieht die Anonymisierung für eine einzelne Buchung vor — das Löschverlangen einer Familie
   * (Issue #129). Dieselbe Wirkung wie der Lauf nach Ablauf der Frist: Die Familie weicht einem
   * Pseudonym, die Notiz fällt, Status und Belegung bleiben. Kein Ereignis.
   *
   * <p>Ob der Sprechtag noch läuft, weiß der Termin nicht; die Antwort kommt als Parameter herein,
   * entschieden wird hier. Eine noch geltende Zusage an einem veröffentlichten Sprechtag bleibt
   * unberührt ({@link BuchungStillActiveException}) — ohne Storno bliebe ein Geistertermin.
   *
   * @param sprechtagVeroeffentlicht ob der Sprechtag dieses Termins gerade veröffentlicht ist
   * @return ob sich etwas geändert hat; {@code false} für eine Buchung, deren Angaben schon
   *     gefallen sind — ein zweiter Klick aus einem alten Tab ist kein Fehler
   * @throws BuchungNotFoundException wenn die Buchung nicht zu diesem Termin gehört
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
          "Die Buchung gilt noch; vor dem Sprechtag wird sie storniert: " + buchungId.value());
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
                    "Buchung gehört nicht zu diesem Termin: " + buchungId.value()));
  }

  /** Angeboten und frei. Abgeleitet, nicht gespeichert. */
  public boolean isBuchbar() {
    return availability == Availability.VERFUEGBAR && activeBuchung().isEmpty();
  }

  /** Die höchstens eine aktive Buchung dieses Slots. */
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

  /** Alle Buchungen dieses Slots, aktive und stornierte, in der Reihenfolge ihres Entstehens. */
  public List<Buchung> buchungen() {
    return List.copyOf(buchungen);
  }
}
