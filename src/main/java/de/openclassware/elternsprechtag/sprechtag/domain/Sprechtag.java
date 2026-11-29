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
 * Ein Sprechtag — Aggregat-Wurzel über seinen Lebenszyklus und seine Zeitstruktur.
 *
 * <p>Die Termine gehören <em>nicht</em> dazu, obwohl sie hier entstehen: Ein Lock über alle rund 600
 * Termine eines Sprechtags würde jede buchende Familie serialisieren, deshalb ist {@link Termin}
 * eine eigene Wurzel (ADR 0003). Der Sprechtag rechnet nur aus, welche Slots es gibt; herstellen tut
 * sie der Materialisierungs-Use-Case.
 *
 * <p>Die tragende Invariante ist das <b>Einfrieren der Zeitstruktur</b>: Datum, Zeitfenster,
 * Slot-Dauer und Klassenliste sind ab {@link SprechtagStatus#VEROEFFENTLICHT} unveränderlich, weil
 * genau aus ihnen die Termine berechnet wurden. Titel, Ort, Hinweistext und Schulkontakt bleiben
 * änderbar — sie beschreiben den Sprechtag, sie bestimmen ihn nicht.
 *
 * <p>Das <b>Zugangs-Token</b> entsteht mit dem Entwurf und ändert sich nie: Ein einmal verteilter
 * Link bleibt gültig, solange es den Sprechtag gibt. Ein neu gewürfeltes Token ließe alle verteilten
 * Links ins Leere laufen, ohne dass die Eltern erfahren, warum (`ABDECKUNG.md`, #117).
 *
 * <p>Die Klassen stehen als {@link KlasseId} darin; die Klasse selbst gehört der Schulorganisation.
 */
public final class Sprechtag extends AggregateRoot {

  private final SprechtagId id;

  /**
   * Der Stand des optimistischen Sperrens, wie er geladen wurde. {@code 0} heißt „noch nie
   * gespeichert". Das Aggregat zählt nicht selbst hoch — das tut der Persistenz-Adapter (ADR 0004).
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

  /** Wann die Buchungen dieses Sprechtags anonymisiert wurden; {@code null} heißt: noch nicht. */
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
    this.date = Objects.requireNonNull(date, "datum");
    this.zeitfenster = Objects.requireNonNull(zeitfenster, "zeitfenster");
    this.slotdauer = Objects.requireNonNull(slotdauer, "slotdauer");
    this.klassen = new ArrayList<>(Objects.requireNonNull(klassen, "klassen"));
    this.status = Objects.requireNonNull(status, "status");
    this.erinnerungLeadTime = Objects.requireNonNull(erinnerungLeadTime, "erinnerungsVorlauf");
    this.anmeldefrist = Objects.requireNonNull(anmeldefrist, "anmeldefrist");
    this.anonymisiertAm = anonymisiertAm;
  }

  /**
   * Ein frischer Entwurf. Nur so entsteht ein Sprechtag — jeder beginnt als Entwurf, mit eigenem
   * Zugangs-Token.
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
   * Setzt einen gespeicherten Sprechtag unverändert wieder zusammen — für den Persistenz-Adapter.
   * Prüft keine Übergänge und meldet kein Ereignis.
   *
   * @param anonymisiertAm darf {@code null} sein — dann ist noch nicht anonymisiert worden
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
   * Ändert, was den Sprechtag beschreibt. Bleibt nach dem Veröffentlichen erlaubt (`ABDECKUNG.md`
   * Z. 90) — ein korrigierter Raum oder ein ergänzter Hinweis erreicht die Eltern über denselben
   * Link. Das Zugangs-Token geht bewusst nicht mit — es ändert sich nie (#117).
   *
   * @throws StatusTransitionException an einem abgesagten oder abgeschlossenen Sprechtag
   */
  public void changeDetails(
      String title, String location, String description, Schulkontakt schulkontakt) {
    requireOpen("bearbeitet");
    this.title = requiredTitle(title);
    this.location = location;
    this.description = description;
    this.schulkontakt = Objects.requireNonNull(schulkontakt, "schulkontakt");
  }

  /**
   * Ändert den Erinnerungsvorlauf. Nicht Teil der Zeitstruktur — er verschiebt keinen Termin und
   * macht keine Buchung ungültig — und bleibt deshalb auch nach dem Veröffentlichen änderbar
   * (ADR 0006). Eine Änderung wirkt erst ab dem nächsten Lauf des Erinnerungs-Schedulers (#107).
   *
   * @throws StatusTransitionException an einem abgesagten oder abgeschlossenen Sprechtag
   */
  public void changeErinnerungLeadTime(ErinnerungLeadTime erinnerungLeadTime) {
    requireOpen("in seinem Erinnerungsvorlauf geändert");
    this.erinnerungLeadTime = Objects.requireNonNull(erinnerungLeadTime, "erinnerungsVorlauf");
  }

  /**
   * Ändert die Anmeldefrist. Nicht Teil der Zeitstruktur — sie erzeugt keinen Termin und macht
   * keine Buchung ungültig — und bleibt deshalb wie der Erinnerungsvorlauf auch nach dem
   * Veröffentlichen änderbar, ausdrücklich auch, um eine abgelaufene Frist wieder zu öffnen
   * (Issue #122).
   *
   * @throws StatusTransitionException an einem abgesagten oder abgeschlossenen Sprechtag
   */
  public void changeAnmeldefrist(Anmeldefrist anmeldefrist) {
    requireOpen("in seiner Anmeldefrist geändert");
    this.anmeldefrist = Objects.requireNonNull(anmeldefrist, "anmeldefrist");
  }

  /**
   * Ob der Elternlink jetzt eine Buchung annimmt: veröffentlicht und der {@link #anmeldeschluss()}
   * noch nicht erreicht. Die eine Stelle, an der das entschieden wird; der Organizer-Nachtrag fragt
   * hier bewusst nicht, er bleibt bis zum Abschluss offen.
   *
   * <p>Weil der Anmeldeschluss spätestens der Beginn des Sprechtags ist, steht über den Elternlink
   * nie ein Slot zur Wahl, der schon begonnen hat (Issue #118) — eine Zeitprüfung je Slot braucht es
   * deshalb nicht.
   */
  public boolean acceptsElternBuchungen(LocalDateTime now) {
    return status == SprechtagStatus.VEROEFFENTLICHT && now.isBefore(anmeldeschluss());
  }

  /**
   * Das Gegenstück zu {@link #acceptsElternBuchungen} für den veröffentlichten Sprechtag: Der
   * {@link #anmeldeschluss()} ist erreicht (Issue #123). Eine Endzeit-Prüfung gibt es
   * hier bewusst nicht — auch nach dem Sprechtag bleibt es dabei, bis {@link
   * #abschliessenIfPast} ihn abschließt. Entwurf, abgesagt und abgeschlossen sind nie „Anmeldung
   * beendet".
   */
  public boolean isAnmeldungBeendet(LocalDateTime now) {
    return status == SprechtagStatus.VEROEFFENTLICHT && !now.isBefore(anmeldeschluss());
  }

  /**
   * Legt die Zeitstruktur fest: Datum, Zeitfenster, Slot-Dauer und teilnehmende Klassen.
   *
   * <p>Nur im Entwurf. Ein <em>unveränderter</em> Aufruf ist überall zulässig — die Oberfläche
   * schickt beim Speichern immer das ganze Formular, und das Einfrieren richtet sich gegen
   * Änderungen, nicht gegen das Wiedervorlegen desselben Standes.
   *
   * @throws RahmenFrozenException wenn sich nach dem Veröffentlichen etwas daran ändern
   *     soll
   */
  public void defineRahmen(
      LocalDate date, Zeitfenster zeitfenster, Slotdauer slotdauer, List<KlasseId> klassen) {
    Objects.requireNonNull(date, "datum");
    Objects.requireNonNull(zeitfenster, "zeitfenster");
    Objects.requireNonNull(slotdauer, "slotdauer");
    Objects.requireNonNull(klassen, "klassen");
    if (isSameRahmen(date, zeitfenster, slotdauer, klassen)) {
      return;
    }
    requireOpen("in seiner Zeitstruktur geändert");
    if (status != SprechtagStatus.ENTWURF) {
      throw new RahmenFrozenException(
          "Datum, Zeitfenster, Slot-Dauer und Klassen liegen ab dem Veröffentlichen fest — die "
              + "Termine sind daraus entstanden. Wer sie ändern muss, sagt ab und legt neu an.");
    }
    this.date = date;
    this.zeitfenster = zeitfenster;
    this.slotdauer = slotdauer;
    this.klassen.clear();
    this.klassen.addAll(klassen);
  }

  private boolean isSameRahmen(
      LocalDate date, Zeitfenster zeitfenster, Slotdauer slotdauer, List<KlasseId> klassen) {
    // Die Klassenliste ist fachlich eine Menge; ihre Reihenfolge steht nirgends und ist deshalb
    // auch keine Änderung.
    return this.date.equals(date)
        && this.zeitfenster.equals(zeitfenster)
        && this.slotdauer.equals(slotdauer)
        && new LinkedHashSet<>(this.klassen).equals(new LinkedHashSet<>(klassen));
  }

  /** Gibt den Sprechtag für die Eltern frei und meldet {@link SprechtagVeroeffentlicht}. */
  public void veroeffentlichen() {
    changeStatusTo(SprechtagStatus.VEROEFFENTLICHT);
    raise(new SprechtagVeroeffentlicht(id));
  }

  /** Sagt den Sprechtag ab und meldet {@link SprechtagAbgesagt}; daran hängt der Elternversand. */
  public void absagen() {
    changeStatusTo(SprechtagStatus.ABGESAGT);
    raise(new SprechtagAbgesagt(id));
  }

  /**
   * Schließt den Sprechtag ab, sobald seine Endzeit verstrichen ist — der Tagesjob (Issue #124).
   * Das ist der einzige Weg nach {@link SprechtagStatus#ABGESCHLOSSEN}: Der Abschluss ist eine
   * Tatsache, kein Handgriff — und braucht deshalb auch keinen Rückweg (#166).
   *
   * @param jetzt der Zeitpunkt, gegen den die Endzeit geprüft wird
   * @return ob der Sprechtag dabei abgeschlossen wurde
   */
  public boolean abschliessenIfPast(LocalDateTime now) {
    if (status != SprechtagStatus.VEROEFFENTLICHT || !endTime().isBefore(now)) {
      return false;
    }
    changeStatusTo(SprechtagStatus.ABGESCHLOSSEN);
    return true;
  }

  /**
   * Ob die Buchungen dieses Sprechtags jetzt zu anonymisieren sind (Issue #126): Die {@link
   * Aufbewahrungsfrist} ist ab der {@link #endTime()} verstrichen, und anonymisiert wurde noch
   * nicht. Der Status zählt nicht — auch ein abgesagter Sprechtag hat Buchungen getragen, und ob der
   * Abschluss-Lauf einmal ausgefallen ist, ändert an der Frist nichts.
   *
   * <p>Einzige Ausnahme ist der Entwurf: Er hat nie Buchungen getragen und bleibt änderbar. Ein
   * Vermerk an ihm überlebte ein neues Datum und hielte den Lauf später von echten Buchungen fern.
   */
  public boolean isAnonymisierungDue(Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    return status != SprechtagStatus.ENTWURF
        && anonymisiertAm == null
        && aufbewahrungsfrist.isExpired(endTime(), now);
  }

  /**
   * Vermerkt, dass die Buchungen dieses Sprechtags anonymisiert sind. Der Use Case ruft das erst,
   * <em>nachdem</em> er jeden Termin anonymisiert und gespeichert hat — bricht er vorher ab, bleibt
   * der Sprechtag fällig und der nächste Lauf wiederholt ihn.
   *
   * @return ob der Vermerk gesetzt wurde; {@code false}, wenn {@link #isAnonymisierungDue}
   *     nicht zutrifft — ein schon gesetzter Zeitpunkt bleibt stehen
   */
  public boolean recordAnonymisierung(Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    if (!isAnonymisierungDue(aufbewahrungsfrist, now)) {
      return false;
    }
    anonymisiertAm = now;
    return true;
  }

  /**
   * Nimmt die Veröffentlichung zurück — für den zu früh veröffentlichten Sprechtag (`ABDECKUNG.md`
   * Z. 91). Die materialisierten Termine verlieren damit ihre Grundlage; sie zu entfernen ist Sache
   * des Use Case.
   *
   * <p>Ob gebucht wurde, weiß der Sprechtag nicht — das steht in den Termin-Aggregaten. Die Antwort
   * kommt deshalb als Parameter herein; über die Folge entscheidet das Aggregat.
   *
   * @param wurdeGebucht ob an diesem Sprechtag jemals gebucht wurde — auch eine inzwischen
   *     stornierte Buchung zählt: Benachrichtigt wurde trotzdem
   * @throws SprechtagHasBuchungenException wenn gebucht wurde; dann führt nur die Absage weiter
   */
  public void revertToEntwurf(boolean wasGebucht) {
    if (wasGebucht) {
      throw new SprechtagHasBuchungenException(
          "An diesem Sprechtag wurde bereits gebucht. Er lässt sich nicht mehr zum Entwurf "
              + "zurücknehmen — wer ihn nicht halten kann, sagt ihn ab; dann erfahren die Eltern "
              + "davon.");
    }
    changeStatusTo(SprechtagStatus.ENTWURF);
  }

  /**
   * Prüft, ob sich dieser Sprechtag löschen lässt — nur als Entwurf (#132). Entfernen tut ihn der
   * Use Case.
   *
   * <p>Eine Frage nach Buchungen braucht es dafür nicht: Termine entstehen erst beim
   * Veröffentlichen, und der Rückweg zum Entwurf gelingt nur, wenn nie gebucht wurde — er verwirft
   * die Termine dabei. Ein Entwurf hat also nie eine Buchung getragen.
   *
   * @throws SprechtagNotLoeschbarException wenn der Sprechtag kein Entwurf ist
   */
  public void requireLoeschbar() {
    if (status != SprechtagStatus.ENTWURF) {
      throw new SprechtagNotLoeschbarException(
          "Nur ein Entwurf lässt sich löschen, dieser Sprechtag ist "
              + status
              + ". Wer einen veröffentlichten Sprechtag nicht halten kann, sagt ihn ab.");
    }
  }

  /**
   * Die Zeiträume der Gespräche, wie sie beim Veröffentlichen materialisiert werden — je Slot einer,
   * chronologisch. Ein Rest-Slot, der nicht mehr voll ins Zeitfenster passt, entfällt
   * (`ABDECKUNG.md` Z. 96).
   *
   * <p>Die Rechnung steht hier und nicht im Use Case: Sie ist die eigentliche Bedeutung von Datum,
   * Zeitfenster und Slot-Dauer — und der Grund, warum diese drei danach festliegen.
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
   * Eine Kopie als frischer Entwurf — gleiche Zeitstruktur und Beschreibung, eigenes Zugangs-Token.
   * Das Token muss neu sein: Zwei Sprechtage am selben Link wären für die Eltern einer — {@link
   * #createEntwurf} würfelt es. Die Anmeldefrist geht unverändert mit — relativ zum Datum gespeichert,
   * passt sie zu jedem neuen.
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
      throw new StatusTransitionException("Ungültiger Statusübergang: " + status + " -> " + target);
    }
    status = target;
  }

  /** Ein Endzustand ist endgültig: Von hier aus wird weder geändert noch weitergeschaltet. */
  private void requireOpen(String action) {
    if (status.isFinalState()) {
      throw new StatusTransitionException(
          "Ein Sprechtag im Status " + status + " wird nicht mehr " + action + ".");
    }
  }

  private static String requiredTitle(String title) {
    Objects.requireNonNull(title, "titel");
    if (title.isBlank()) {
      throw new IllegalArgumentException("Ein Sprechtag ohne Titel ist in keiner Liste zu finden");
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

  /** Darf {@code null} sein. */
  public String location() {
    return location;
  }

  /** Darf {@code null} sein. */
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
   * Der Zeitpunkt, an dem der Sprechtag vorbei ist: sein Datum zur Endzeit des Zeitfensters. Ab
   * hier schließt ihn der Tagesjob ab (#124), ab hier läuft auch die Aufbewahrungsfrist (#126).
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

  /** Wann die Buchungen anonymisiert wurden; leer, solange die Aufbewahrungsfrist läuft. */
  public Optional<LocalDateTime> anonymisiertAm() {
    return Optional.ofNullable(anonymisiertAm);
  }

  /**
   * Ab wann der Elternlink keine Buchung mehr annimmt — ausschließlich; siehe {@link
   * Anmeldefrist#anmeldeschlussFor}.
   */
  public LocalDateTime anmeldeschluss() {
    return anmeldefrist.anmeldeschlussFor(date, zeitfenster.start());
  }
}
