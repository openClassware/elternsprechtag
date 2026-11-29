package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Eine Buchung auf einem Slot — <em>innere Entity</em> von {@link Termin}, kein eigenes Aggregat
 * (ADR 0003). Sie wird nur über ihren Root erzeugt und verändert; nach außen ist sie lesbar.
 *
 * <p>Alles, was sie zum Anzeigen braucht, trägt sie selbst: {@link Familie} und
 * {@link Buchungsziel} sind Stand zum Buchungszeitpunkt, kein Verweis in fremde Stammdaten.
 */
public final class Buchung {

  private final BuchungId id;
  private final LocalDateTime createdAt;
  private Familie familie;
  private final Buchungsziel buchungsziel;
  private Notiz notiz;
  private BuchungStatus status;

  /**
   * Wann die Erinnerung <em>vorgemerkt</em> wurde — gesetzt vor dem Versand, als Schutz gegen einen
   * zweiten. Ob sie die Familie erreicht hat, steht nicht hier, sondern in der {@link Zustellung}
   * der Art {@link MailType#ERINNERUNG} (Issue #110). Der Name ist älter als diese Unterscheidung.
   */
  private LocalDateTime erinnerungSentAt;

  /** Wann Familie und Notiz einem Pseudonym gewichen sind; {@code null} heißt: noch nicht. */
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
    this.createdAt = Objects.requireNonNull(createdAt, "erstelltAm");
    this.familie = Objects.requireNonNull(familie, "familie");
    this.buchungsziel = Objects.requireNonNull(buchungsziel, "ziel");
    this.status = Objects.requireNonNull(status, "status");
    this.notiz = notiz;
    this.erinnerungSentAt = erinnerungSentAt;
    this.anonymisiertAm = anonymisiertAm;
  }

  /**
   * Frisch zugesagte Buchung. Nur für {@link Termin} — die Invariante „ein Slot, höchstens eine
   * aktive Buchung" prüft der Root, und er ist die einzige Stelle, die das kann.
   *
   * @param notiz darf {@code null} sein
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
   * Setzt eine gespeicherte Buchung unverändert wieder zusammen — für den Persistenz-Adapter. Prüft
   * keine Invarianten: Was in der Datenbank steht, ist schon geschehen.
   *
   * @param notiz darf {@code null} sein
   * @param erinnerungVersendetAm darf {@code null} sein — dann ist noch keine Erinnerung
   *     vorgemerkt worden
   * @param anonymisiertAm darf {@code null} sein — dann trägt die Buchung noch die Angaben der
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

  /** Nimmt die Zusage zurück; gibt zurück, ob sich dadurch etwas geändert hat. */
  boolean stornieren() {
    if (status == BuchungStatus.STORNIERT) {
      return false;
    }
    status = BuchungStatus.STORNIERT;
    return true;
  }

  /**
   * Merkt die Erinnerung vor; gibt zurück, ob sich dadurch etwas geändert hat. Nur für
   * {@link Termin} — er ist die einzige Stelle, die eine Buchung ändert. Verschickt wird erst nach
   * dem Commit; den Ausgang hält die {@link Zustellung} fest.
   *
   * <p>Kein Versand für eine bereits erinnerte oder eine stornierte Buchung (Issue #107,
   * `ABDECKUNG.md` Z. 250): Beides meldet {@code false}, ohne den Zeitstempel zu berühren.
   */
  boolean remind(LocalDateTime now) {
    if (status != BuchungStatus.ZUGESAGT || erinnerungSentAt != null) {
      return false;
    }
    erinnerungSentAt = Objects.requireNonNull(now, "jetzt");
    return true;
  }

  /**
   * Ersetzt die Familie durch ein Pseudonym und leert die Notiz — nach Ablauf der Frist (Issue
   * #126) oder vorgezogen auf Verlangen der Familie (#129). Nur für {@link Termin}. Status, Ziel und
   * Zeitstempel bleiben — sie sind die Auslastung, nicht die Person.
   *
   * <p>Ein zweiter Aufruf überschreibt das Pseudonym nur ein weiteres Mal; der Vermerk
   * {@code anonymisiertAm} behält den ersten Zeitpunkt — da sind die Angaben gefallen.
   */
  void anonymisieren(Familie replacement, LocalDateTime now) {
    familie = Objects.requireNonNull(replacement, "ersatz");
    notiz = null;
    if (anonymisiertAm == null) {
      anonymisiertAm = Objects.requireNonNull(now, "jetzt");
    }
  }

  /** Ob die Angaben der Familie bereits einem Pseudonym gewichen sind. */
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
