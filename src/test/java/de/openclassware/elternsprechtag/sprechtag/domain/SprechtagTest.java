package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Die Invarianten des Sprechtags — plain JUnit, ohne Spring und ohne Datenbank.
 *
 * <p>Das ist der Punkt des Aggregats: Die fünf offenen {@code muss}-Fälle aus `ABDECKUNG.md`
 * (Z. 87–89, 92, 93) hatten alle dieselbe Ursache — es gab kein Objekt, das die Regel durchsetzt,
 * und damit auch keine Stelle, an der sie sich prüfen ließ. Jetzt gibt es beides.
 */
class SprechtagTest {

  private static final LocalDate DATE = LocalDate.of(2026, 7, 20);
  private static final Zeitfenster AFTERNOON =
      new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(15, 0));
  private static final Slotdauer QUARTER_HOUR = Slotdauer.ofMinutes(15);
  private static final KlasseId KLASSE_5A = KlasseId.of(java.util.UUID.randomUUID());
  private static final KlasseId KLASSE_7B = KlasseId.of(java.util.UUID.randomUUID());

  private static Sprechtag entwurf() {
    return Sprechtag.createEntwurf(
        "Frühling",
        "Aula",
        "Bitte pünktlich",
        Schulkontakt.of("Sekretariat, Tel. 0123 456789"),
        DATE,
        AFTERNOON,
        QUARTER_HOUR,
        List.of(KLASSE_5A),
        ErinnerungLeadTime.KEINE,
        Anmeldefrist.DEFAULT);
  }

  private static Sprechtag veroeffentlicht() {
    Sprechtag sprechtag = entwurf();
    sprechtag.veroeffentlichen();
    sprechtag.pullDomainEvents();
    return sprechtag;
  }

  /** Abgeschlossen auf dem einzigen Weg, den es gibt: nach der Endzeit (#166). */
  private static Sprechtag abgeschlossen() {
    Sprechtag sprechtag = veroeffentlicht();
    sprechtag.abschliessenIfPast(DATE.plusDays(1).atStartOfDay());
    return sprechtag;
  }

  @Nested
  class Create {

    @Test
    void eachSprechtagStartsAsEntwurf() {
      assertThat(entwurf().status()).isEqualTo(SprechtagStatus.ENTWURF);
    }

    @Test
    void withoutTitleItIsFoundInNoList() {
      assertThatThrownBy(
              () ->
                  Sprechtag.createEntwurf(
                      "  ",
                      null,
                      null,
                      Schulkontakt.of("Sekretariat"),
                      DATE,
                      AFTERNOON,
                      QUARTER_HOUR,
                      List.of(KLASSE_5A),
                      ErinnerungLeadTime.KEINE,
                      Anmeldefrist.DEFAULT))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class Rahmen {

    /** `ABDECKUNG.md` Z. 87 — Zeitfenster oder Slot-Dauer nach dem Veröffentlichen ändern. */
    @Test
    void changingTheZeitfensterAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () ->
                  sprechtag.defineRahmen(
                      DATE,
                      new Zeitfenster(LocalTime.of(16, 0), LocalTime.of(18, 0)),
                      QUARTER_HOUR,
                      List.of(KLASSE_5A)))
          .isInstanceOf(RahmenFrozenException.class)
          .hasMessageContaining("Termine");

      assertThat(sprechtag.zeitfenster()).isEqualTo(AFTERNOON);
    }

    /** `ABDECKUNG.md` Z. 87 — dasselbe für die Slot-Dauer. */
    @Test
    void changingTheSlotdauerAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () ->
                  sprechtag.defineRahmen(
                      DATE, AFTERNOON, Slotdauer.ofMinutes(30), List.of(KLASSE_5A)))
          .isInstanceOf(RahmenFrozenException.class);

      assertThat(sprechtag.slotdauer()).isEqualTo(QUARTER_HOUR);
    }

    @Test
    void changingTheDateAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () ->
                  sprechtag.defineRahmen(
                      DATE.plusDays(7), AFTERNOON, QUARTER_HOUR, List.of(KLASSE_5A)))
          .isInstanceOf(RahmenFrozenException.class);
    }

    /** `ABDECKUNG.md` Z. 88 — Klasse hinzufügen, nachdem veröffentlicht wurde. */
    @Test
    void addingAKlasseAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () ->
                  sprechtag.defineRahmen(
                      DATE, AFTERNOON, QUARTER_HOUR, List.of(KLASSE_5A, KLASSE_7B)))
          .isInstanceOf(RahmenFrozenException.class);

      assertThat(sprechtag.klassen()).containsExactly(KLASSE_5A);
    }

    /**
     * `ABDECKUNG.md` Z. 89 — Klasse entfernen, deren Eltern gebucht haben. Gebucht wird erst nach
     * dem Veröffentlichen; dieselbe Sperre deckt den Fall deshalb mit ab.
     */
    @Test
    void removingAKlasseAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () -> sprechtag.defineRahmen(DATE, AFTERNOON, QUARTER_HOUR, List.of()))
          .isInstanceOf(RahmenFrozenException.class);
    }

    /**
     * Die Oberfläche schickt beim Speichern immer das ganze Formular. Wer nur den Titel ändert,
     * legt die unveränderte Zeitstruktur erneut vor — das ist keine Änderung und darf nicht
     * scheitern.
     */
    @Test
    void resubmittingTheUnchangedRahmen_isAllowed() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatCode(
              () ->
                  sprechtag.defineRahmen(
                      DATE, AFTERNOON, QUARTER_HOUR, List.of(KLASSE_5A)))
          .doesNotThrowAnyException();
    }

    /** Die Klassenliste ist fachlich eine Menge — ihre Reihenfolge ist keine Änderung. */
    @Test
    void reorderedListOfKlassenIsNoChange() {
      Sprechtag sprechtag = entwurf();
      sprechtag.defineRahmen(
          DATE, AFTERNOON, QUARTER_HOUR, List.of(KLASSE_5A, KLASSE_7B));
      sprechtag.veroeffentlichen();

      assertThatCode(
              () ->
                  sprechtag.defineRahmen(
                      DATE, AFTERNOON, QUARTER_HOUR, List.of(KLASSE_7B, KLASSE_5A)))
          .doesNotThrowAnyException();
    }

    @Test
    void inTheEntwurfEverythingIsChangeable() {
      Sprechtag sprechtag = entwurf();

      sprechtag.defineRahmen(
          DATE.plusDays(1),
          new Zeitfenster(LocalTime.of(16, 0), LocalTime.of(18, 0)),
          Slotdauer.ofMinutes(20),
          List.of(KLASSE_7B));

      assertThat(sprechtag.date()).isEqualTo(DATE.plusDays(1));
      assertThat(sprechtag.slotdauer()).isEqualTo(Slotdauer.ofMinutes(20));
      assertThat(sprechtag.klassen()).containsExactly(KLASSE_7B);
    }
  }

  @Nested
  class Details {

    /** `ABDECKUNG.md` Z. 90 — Titel, Ort und Hinweistext bleiben nach dem Veröffentlichen erlaubt. */
    @Test
    void changingTitleAndLocationAfterVeroeffentlichen_staysAllowed() {
      Sprechtag sprechtag = veroeffentlicht();

      sprechtag.changeDetails(
          "Frühling (Raumänderung)",
          "Turnhalle",
          "Neuer Hinweis",
          Schulkontakt.of("Sekretariat"));

      assertThat(sprechtag.title()).isEqualTo("Frühling (Raumänderung)");
      assertThat(sprechtag.location()).isEqualTo("Turnhalle");
    }

    /** #117 — der verteilte Link bleibt gültig, was auch immer am Sprechtag geändert wird. */
    @Test
    void accessTokenStaysWhenChangingTheDetails() {
      Sprechtag sprechtag = veroeffentlicht();
      AccessToken before = sprechtag.accessToken();

      sprechtag.changeDetails("Neu", "Turnhalle", null, Schulkontakt.of("Sekretariat"));

      assertThat(sprechtag.accessToken()).isEqualTo(before);
    }

    @Test
    void eachEntwurfGetsItsOwnAccessToken() {
      assertThat(entwurf().accessToken()).isNotEqualTo(entwurf().accessToken());
    }

    /** `ABDECKUNG.md` Z. 93 — ein abgesagter Sprechtag wird nicht über „Speichern" wiederbelebt. */
    @Test
    void abgesagterSprechtagIsNoLongerEdited() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThatThrownBy(
              () ->
                  sprechtag.changeDetails(
                      "Doch wieder da",
                      null,
                      null,
                      Schulkontakt.of("Sekretariat")))
          .isInstanceOf(StatusTransitionException.class);
    }

    @Test
    void abgeschlossenerSprechtagIsNoLongerEdited() {
      Sprechtag sprechtag = abgeschlossen();

      assertThatThrownBy(
              () ->
                  sprechtag.defineRahmen(
                      DATE.plusDays(1), AFTERNOON, QUARTER_HOUR, List.of(KLASSE_5A)))
          .isInstanceOf(StatusTransitionException.class);
    }
  }

  @Nested
  class Erinnerung {

    @Test
    void defaultIsNoErinnerung() {
      assertThat(entwurf().erinnerungLeadTime()).isEqualTo(ErinnerungLeadTime.KEINE);
    }

    /** Nicht Teil der Zeitstruktur — bleibt anders als diese auch nach dem Veröffentlichen offen. */
    @Test
    void staysChangeableAfterVeroeffentlichen() {
      Sprechtag sprechtag = veroeffentlicht();

      sprechtag.changeErinnerungLeadTime(ErinnerungLeadTime.ZWEI_TAGE);

      assertThat(sprechtag.erinnerungLeadTime()).isEqualTo(ErinnerungLeadTime.ZWEI_TAGE);
    }

    @Test
    void abgesagterSprechtagNoLongerChangesTheErinnerungLeadTime() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThatThrownBy(
              () -> sprechtag.changeErinnerungLeadTime(ErinnerungLeadTime.EIN_TAG))
          .isInstanceOf(StatusTransitionException.class);
    }

    @Test
    void abgeschlossenerSprechtagNoLongerChangesTheErinnerungLeadTime() {
      Sprechtag sprechtag = abgeschlossen();

      assertThatThrownBy(
              () -> sprechtag.changeErinnerungLeadTime(ErinnerungLeadTime.EIN_TAG))
          .isInstanceOf(StatusTransitionException.class);
    }
  }

  /** Issue #122 — wie lange der Elternlink Buchungen annimmt. */
  @Nested
  class Anmeldung {

    private static final LocalDateTime LONG_BEFORE = DATE.minusDays(10).atTime(12, 0);
    private static final LocalDateTime AFTERWARDS = DATE.plusDays(1).atTime(12, 0);

    /** Frist 3: Der dritte Tag vorher zählt ganz, die Mitternacht danach schließt. */
    @Test
    void anmeldeschlussIsMidnightAfterTheLastDay() {
      Sprechtag sprechtag = entwurf();
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(3));

      assertThat(sprechtag.anmeldeschluss()).isEqualTo(DATE.minusDays(2).atStartOfDay());
    }

    /** „Anmeldung bis 19.07." meint den ganzen 19.07. */
    @Test
    void onTheLastDayShortlyBeforeMidnight_itStillAcceptsElternBuchungen() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThat(sprechtag.acceptsElternBuchungen(DATE.minusDays(1).atTime(23, 59))).isTrue();
    }

    @Test
    void fromMidnightAfterTheLastDay_itNoLongerAcceptsElternBuchungen() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThat(sprechtag.acceptsElternBuchungen(DATE.atStartOfDay())).isFalse();
    }

    /** Issue #118 — bei Frist 0 schließt die Anmeldung mit dem Beginn, nicht um Mitternacht. */
    @Test
    void atAnmeldefristZero_itAcceptsElternBuchungenUntilShortlyBeforeTheStart() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0));

      assertThat(sprechtag.acceptsElternBuchungen(DATE.atTime(13, 59))).isTrue();
    }

    /** Issue #118 — sonst ließe sich um 14:30 ein Slot für 14:15 buchen. */
    @Test
    void atAnmeldefristZero_itNoLongerAcceptsElternBuchungenFromTheStart() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0));

      assertThat(sprechtag.acceptsElternBuchungen(DATE.atTime(AFTERNOON.start()))).isFalse();
      assertThat(sprechtag.isAnmeldungBeendet(DATE.atTime(AFTERNOON.start()))).isTrue();
    }

    @Test
    void entwurfAcceptsNoElternBuchungen() {
      assertThat(entwurf().acceptsElternBuchungen(LONG_BEFORE)).isFalse();
    }

    @Test
    void abgesagterSprechtagAcceptsNoElternBuchungen() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThat(sprechtag.acceptsElternBuchungen(LONG_BEFORE)).isFalse();
    }

    @Test
    void abgeschlossenerSprechtagAcceptsNoElternBuchungen() {
      assertThat(abgeschlossen().acceptsElternBuchungen(LONG_BEFORE)).isFalse();
    }

    @Test
    void shortlyBeforeTheAnmeldeschluss_anmeldungIsNotYetBeendet() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThat(sprechtag.isAnmeldungBeendet(sprechtag.anmeldeschluss().minusMinutes(1)))
          .isFalse();
    }

    @Test
    void atTheAnmeldeschluss_anmeldungIsBeendet() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThat(sprechtag.isAnmeldungBeendet(sprechtag.anmeldeschluss())).isTrue();
    }

    /** Auch nach der Endzeit — bis der Tagesjob abschließt, bleibt es „Anmeldung beendet". */
    @Test
    void afterTheEndTime_anmeldungIsBeendetUntilTheAbschluss() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThat(sprechtag.isAnmeldungBeendet(AFTERWARDS)).isTrue();
    }

    @Test
    void inTheEntwurfAnmeldungIsNeverBeendet() {
      assertThat(entwurf().isAnmeldungBeendet(AFTERWARDS)).isFalse();
    }

    @Test
    void afterTheAbsageAnmeldungIsNeverBeendet() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThat(sprechtag.isAnmeldungBeendet(AFTERWARDS)).isFalse();
    }

    @Test
    void afterTheAbschlussAnmeldungIsNeverBeendet() {
      assertThat(abgeschlossen().isAnmeldungBeendet(AFTERWARDS)).isFalse();
    }

    /** Die Anmeldung verlängern, wenn sich zu wenige eingetragen haben. */
    @Test
    void expiredAnmeldefristCanBeReopenedAfterVeroeffentlichen() {
      Sprechtag sprechtag = veroeffentlicht();
      LocalDateTime now = DATE.minusDays(1).atTime(12, 0);
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(5));
      assertThat(sprechtag.acceptsElternBuchungen(now)).isFalse();

      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0));

      assertThat(sprechtag.acceptsElternBuchungen(now)).isTrue();
    }

    @Test
    void abgesagterSprechtagNoLongerChangesTheAnmeldefrist() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThatThrownBy(() -> sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0)))
          .isInstanceOf(StatusTransitionException.class);
    }

    @Test
    void abgeschlossenerSprechtagNoLongerChangesTheAnmeldefrist() {
      Sprechtag sprechtag = abgeschlossen();

      assertThatThrownBy(() -> sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0)))
          .isInstanceOf(StatusTransitionException.class);
    }
  }

  @Nested
  class StatusTransitions {

    @Test
    void veroeffentlichenRaisesADomainEvent() {
      Sprechtag sprechtag = entwurf();

      sprechtag.veroeffentlichen();

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
      assertThat(sprechtag.pullDomainEvents())
          .containsExactly(new SprechtagVeroeffentlicht(sprechtag.id()));
    }

    @Test
    void absagenRaisesADomainEvent() {
      Sprechtag sprechtag = veroeffentlicht();

      sprechtag.absagen();

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.ABGESAGT);
      assertThat(sprechtag.pullDomainEvents())
          .containsExactly(new SprechtagAbgesagt(sprechtag.id()));
    }

    @Test
    void abgesagterSprechtagCannotBeVeroeffentlichtAgain() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThatThrownBy(sprechtag::veroeffentlichen).isInstanceOf(StatusTransitionException.class);
    }

    /** `ABDECKUNG.md` Z. 91 — zu früh veröffentlicht, noch keine Buchung. */
    @Test
    void revertToEntwurfWithoutBuchung_isAllowed() {
      Sprechtag sprechtag = veroeffentlicht();

      sprechtag.revertToEntwurf(false);

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.ENTWURF);
    }

    /** `ABDECKUNG.md` Z. 92 — zurück auf Entwurf, obwohl gebucht wurde. */
    @Test
    void revertToEntwurfWithBuchung_refersToTheAbsage() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(() -> sprechtag.revertToEntwurf(true))
          .isInstanceOf(SprechtagHasBuchungenException.class)
          .hasMessageContaining("sagt ihn ab");

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    }

    @Test
    void entwurfCannotBeReverted() {
      Sprechtag sprechtag = entwurf();

      assertThatThrownBy(() -> sprechtag.revertToEntwurf(false))
          .isInstanceOf(StatusTransitionException.class);
    }
  }

  /** `ABDECKUNG.md` Z. 431 — der Sprechtag schließt sich nach Ablauf der Endzeit selbst ab. */
  @Nested
  class AutomaticAbschluss {

    @Test
    void afterTheEndTime_isAbgeschlossenWithoutDomainEvent() {
      Sprechtag sprechtag = veroeffentlicht();

      boolean abgeschlossen = sprechtag.abschliessenIfPast(DATE.atTime(15, 1));

      assertThat(abgeschlossen).isTrue();
      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.ABGESCHLOSSEN);
      assertThat(sprechtag.pullDomainEvents()).isEmpty();
    }

    /**
     * Vor der Endzeit gibt es keinen Abschluss — und weil es keinen Handabschluss gibt, auch sonst
     * keinen Weg dorthin (#166).
     */
    @Test
    void onTheDayItselfBeforeTheEndTime_staysVeroeffentlicht() {
      Sprechtag sprechtag = veroeffentlicht();

      boolean abgeschlossen = sprechtag.abschliessenIfPast(DATE.atTime(14, 59));

      assertThat(abgeschlossen).isFalse();
      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    }

    /** Das Read-Modell darf veraltet sein — was nicht mehr veröffentlicht ist, übergeht der Job. */
    @Test
    void onlyVeroeffentlichteAreAbgeschlossen_theRestStaysWithoutError() {
      Sprechtag entwurf = entwurf();
      Sprechtag abgesagt = veroeffentlicht();
      abgesagt.absagen();
      Sprechtag abgeschlossen = abgeschlossen();
      var afterwards = DATE.plusDays(1).atStartOfDay();

      assertThat(entwurf.abschliessenIfPast(afterwards)).isFalse();
      assertThat(abgesagt.abschliessenIfPast(afterwards)).isFalse();
      assertThat(abgeschlossen.abschliessenIfPast(afterwards)).isFalse();
      assertThat(entwurf.status()).isEqualTo(SprechtagStatus.ENTWURF);
      assertThat(abgesagt.status()).isEqualTo(SprechtagStatus.ABGESAGT);
      assertThat(abgeschlossen.status()).isEqualTo(SprechtagStatus.ABGESCHLOSSEN);
    }
  }

  /**
   * `ABDECKUNG.md` Z. 433–434 — die Aufbewahrungsfrist läuft ab der Endzeit, nicht ab dem
   * Statuswechsel, und gilt auch für den abgesagten Sprechtag (Issue #126).
   */
  @Nested
  class Anonymisierung {

    private final Aufbewahrungsfrist aufbewahrungsfrist = Aufbewahrungsfrist.ofDays(30);

    /** Endzeit 20.07. 15:00 — die Frist endet am 19.08. um 15:00. */
    private final LocalDateTime afterExpiry = DATE.plusDays(30).atTime(15, 1);

    @Test
    void afterExpiryOfTheAufbewahrungsfrist_theTimestampIsRecorded() {
      Sprechtag sprechtag = abgeschlossen();

      boolean recorded = sprechtag.recordAnonymisierung(aufbewahrungsfrist, afterExpiry);

      assertThat(recorded).isTrue();
      assertThat(sprechtag.anonymisiertAm()).contains(afterExpiry);
      assertThat(sprechtag.pullDomainEvents()).isEmpty();
    }

    @Test
    void beforeExpiryOfTheAufbewahrungsfrist_nothingIsDue() {
      Sprechtag sprechtag = abgeschlossen();
      LocalDateTime justBefore = DATE.plusDays(30).atTime(14, 59);

      assertThat(sprechtag.isAnonymisierungDue(aufbewahrungsfrist, justBefore)).isFalse();
      assertThat(sprechtag.recordAnonymisierung(aufbewahrungsfrist, justBefore)).isFalse();
      assertThat(sprechtag.anonymisiertAm()).isEmpty();
    }

    /** Die Frist hängt an der Endzeit — auch ein abgesagter Sprechtag hat eine. */
    @Test
    void abgesagterSprechtagIsAnonymisiertToo() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThat(sprechtag.isAnonymisierungDue(aufbewahrungsfrist, afterExpiry)).isTrue();
    }

    /** Ob der Abschluss-Lauf einmal ausgefallen ist, spielt keine Rolle. */
    @Test
    void stillVeroeffentlichterSprechtagIsAnonymisiertToo() {
      assertThat(veroeffentlicht().isAnonymisierungDue(aufbewahrungsfrist, afterExpiry)).isTrue();
    }

    /**
     * Ein Entwurf hat nie Buchungen getragen — und bleibt änderbar: Ein Vermerk daran überlebte ein
     * neues Datum und hielte den Lauf später von echten Buchungen fern.
     */
    @Test
    void entwurfIsNeverDue() {
      Sprechtag entwurf = entwurf();

      assertThat(entwurf.isAnonymisierungDue(aufbewahrungsfrist, afterExpiry)).isFalse();
      assertThat(entwurf.recordAnonymisierung(aufbewahrungsfrist, afterExpiry)).isFalse();
    }

    @Test
    void onceRecorded_theFirstTimestampStays() {
      Sprechtag sprechtag = abgeschlossen();
      sprechtag.recordAnonymisierung(aufbewahrungsfrist, afterExpiry);

      assertThat(sprechtag.isAnonymisierungDue(aufbewahrungsfrist, afterExpiry.plusDays(1)))
          .isFalse();
      assertThat(sprechtag.recordAnonymisierung(aufbewahrungsfrist, afterExpiry.plusDays(1)))
          .isFalse();
      assertThat(sprechtag.anonymisiertAm()).contains(afterExpiry);
    }

    @Test
    void theCopyStartsWithoutRecord() {
      Sprechtag sprechtag = abgeschlossen();
      sprechtag.recordAnonymisierung(aufbewahrungsfrist, afterExpiry);

      assertThat(sprechtag.duplicate().anonymisiertAm()).isEmpty();
    }

    /**
     * Der Tag, den die Sprechtag-Liste als letzten nennt (Issue #128): Zu seinem Beginn läuft die
     * Frist noch — ein nächtlicher Lauf in dieser Nacht lässt die Daten stehen —, zu Beginn des
     * Folgetags ist sie verstrichen.
     */
    @Test
    void availableUntil_isTheDayTheAufbewahrungsfristEnds() {
      LocalDateTime endTime = DATE.atTime(15, 0);

      assertThat(aufbewahrungsfrist.availableUntil(endTime)).isEqualTo(LocalDate.of(2026, 8, 19));
    }

    @Test
    void availableUntil_atTheStartOfTheDayItStillRuns_atTheStartOfTheNextDayNoLonger() {
      LocalDateTime lateEvening = DATE.atTime(23, 30);

      LocalDate lastDay = aufbewahrungsfrist.availableUntil(lateEvening);

      assertThat(lastDay).isEqualTo(LocalDate.of(2026, 8, 19));
      assertThat(aufbewahrungsfrist.isExpired(lateEvening, lastDay.atStartOfDay())).isFalse();
      assertThat(aufbewahrungsfrist.isExpired(lateEvening, lastDay.plusDays(1).atStartOfDay()))
          .isTrue();
    }

    @Test
    void aufbewahrungsfristWithoutDaysDoesNotExist() {
      assertThatThrownBy(() -> Aufbewahrungsfrist.ofDays(0))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class Slots {

    @Test
    void oneTimeRangePerSlot() {
      List<TimeRange> slots = entwurf().slots();

      assertThat(slots).hasSize(4);
      assertThat(slots.get(0).start()).isEqualTo(DATE.atTime(14, 0));
      assertThat(slots.get(0).end()).isEqualTo(DATE.atTime(14, 15));
      assertThat(slots.get(3).start()).isEqualTo(DATE.atTime(14, 45));
    }

    /** `ABDECKUNG.md` Z. 96 — ein Rest-Slot, der nicht mehr voll passt, entfällt. */
    @Test
    void remainingSlotThatNoLongerFullyFitsIsDropped() {
      Sprechtag sprechtag = entwurf();
      sprechtag.defineRahmen(
          DATE,
          new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(14, 50)),
          Slotdauer.ofMinutes(20),
          List.of(KLASSE_5A));

      // 14:00 und 14:20 passen; 14:40 + 20 = 15:00 liegt hinter 14:50.
      assertThat(sprechtag.slots()).hasSize(2);
    }

    @Test
    void zeitfensterShorterThanASlot_yieldsNoSlot() {
      Sprechtag sprechtag = entwurf();
      sprechtag.defineRahmen(
          DATE,
          new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(14, 10)),
          QUARTER_HOUR,
          List.of(KLASSE_5A));

      assertThat(sprechtag.slots()).isEmpty();
    }
  }

  @Nested
  class Duplicate {

    @Test
    void copyIsAnEntwurfWithItsOwnToken() {
      Sprechtag original = veroeffentlicht();

      Sprechtag copy = original.duplicate();

      assertThat(copy.status()).isEqualTo(SprechtagStatus.ENTWURF);
      assertThat(copy.id()).isNotEqualTo(original.id());
      assertThat(copy.accessToken()).isNotEqualTo(original.accessToken());
      assertThat(copy.title()).isEqualTo(original.title());
      assertThat(copy.klassen()).isEqualTo(original.klassen());
      assertThat(copy.schulkontakt()).isEqualTo(original.schulkontakt());
    }

    /** Relativ gespeichert, ist die Frist für jedes neue Datum richtig — keine tot geborene Kopie. */
    @Test
    void copyTakesOverTheAnmeldefrist() {
      Sprechtag original = entwurf();
      original.changeAnmeldefrist(Anmeldefrist.ofDays(4));

      Sprechtag copy = original.duplicate();

      assertThat(copy.anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(4));
    }
  }

  /** `ABDECKUNG.md`, Phase 6 — Löschen räumt Fehlgriffe auf, es lässt keine Belege verschwinden. */
  @Nested
  class Loeschen {

    @Test
    void entwurfCanBeGeloescht() {
      assertThatCode(() -> entwurf().requireLoeschbar()).doesNotThrowAnyException();
    }

    /** Der Rückweg gelingt nur ohne Buchung — danach ist er ein Entwurf wie jeder andere. */
    @Test
    void revertedEntwurfCanBeGeloescht() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.revertToEntwurf(false);

      assertThatCode(sprechtag::requireLoeschbar).doesNotThrowAnyException();
    }

    @Test
    void veroeffentlichterSprechtagIsNotGeloescht() {
      assertThatThrownBy(() -> veroeffentlicht().requireLoeschbar())
          .isInstanceOf(SprechtagNotLoeschbarException.class);
    }

    @Test
    void abgesagterSprechtagIsNotGeloescht() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThatThrownBy(sprechtag::requireLoeschbar)
          .isInstanceOf(SprechtagNotLoeschbarException.class);
    }

    @Test
    void abgeschlossenerSprechtagIsNotGeloescht() {
      assertThatThrownBy(() -> abgeschlossen().requireLoeschbar())
          .isInstanceOf(SprechtagNotLoeschbarException.class);
    }
  }

  @Nested
  class Values {

    @Test
    void zeitfensterWithoutDurationDoesNotExist() {
      assertThatThrownBy(() -> new Zeitfenster(LocalTime.of(15, 0), LocalTime.of(15, 0)))
          .isInstanceOf(IllegalArgumentException.class);
    }

    /** `ABDECKUNG.md` Z. 95 — eine leere Slot-Dauer kommt gar nicht erst durch. */
    @Test
    void slotdauerMustBePositive() {
      assertThatThrownBy(() -> Slotdauer.ofMinutes(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void schulkontaktMustNotBeEmpty() {
      assertThatThrownBy(() -> Schulkontakt.of("   \n  "))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void schulkontaktIsStoredTrimmed() {
      assertThat(Schulkontakt.of("  Sekretariat  ").text()).isEqualTo("Sekretariat");
    }

    @Test
    void emptyAccessTokenGivesNoAccess() {
      assertThatThrownBy(() -> AccessToken.of(" ")).isInstanceOf(IllegalArgumentException.class);
    }
  }
}
