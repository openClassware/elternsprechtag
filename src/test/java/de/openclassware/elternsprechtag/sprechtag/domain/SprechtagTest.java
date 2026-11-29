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
 * The invariants of the Sprechtag — plain JUnit, without Spring and without a database.
 *
 * <p>That is the point of the aggregate: the five open {@code muss} cases from `ABDECKUNG.md`
 * (lines 87–89, 92, 93) all had the same cause — there was no object that enforces the rule, and
 * thereby no place where it could be checked either. Now there are both.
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

  /** Abgeschlossen in the only way there is: after the end time (#166). */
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

    /** `ABDECKUNG.md` line 87 — changing Zeitfenster or Slotdauer after the Veröffentlichen. */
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

    /** `ABDECKUNG.md` line 87 — the same for the Slotdauer. */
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

    /** `ABDECKUNG.md` line 88 — adding a Klasse after the Veröffentlichen. */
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
     * `ABDECKUNG.md` line 89 — removing a Klasse whose Eltern have made a Buchung. A Buchung is
     * only made after the Veröffentlichen; the same lock therefore covers the case as well.
     */
    @Test
    void removingAKlasseAfterVeroeffentlichen_isLocked() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(
              () -> sprechtag.defineRahmen(DATE, AFTERNOON, QUARTER_HOUR, List.of()))
          .isInstanceOf(RahmenFrozenException.class);
    }

    /**
     * The user interface always sends the whole form when saving. Whoever only changes the title
     * submits the unchanged Rahmen again — that is no change and must not fail.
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

    /** To the domain the list of Klassen is a set — its order is no change. */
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

    /**
     * `ABDECKUNG.md` line 90 — title, location and notice text stay allowed after the
     * Veröffentlichen.
     */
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

    /** #117 — the distributed link stays valid, whatever is changed about the Sprechtag. */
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

    /** `ABDECKUNG.md` line 93 — an abgesagter Sprechtag is not revived through "Speichern". */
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

    /** Not part of the Rahmen — unlike it, stays open after the Veröffentlichen too. */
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

  /** Issue #122 — how long the Zugangs-Link accepts Buchungen. */
  @Nested
  class Anmeldung {

    private static final LocalDateTime LONG_BEFORE = DATE.minusDays(10).atTime(12, 0);
    private static final LocalDateTime AFTERWARDS = DATE.plusDays(1).atTime(12, 0);

    /** Anmeldefrist 3: the third day before counts in full, the midnight after it closes. */
    @Test
    void anmeldeschlussIsMidnightAfterTheLastDay() {
      Sprechtag sprechtag = entwurf();
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(3));

      assertThat(sprechtag.anmeldeschluss()).isEqualTo(DATE.minusDays(2).atStartOfDay());
    }

    /** "Anmeldung bis 19.07." means the whole of 19.07. */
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

    /** Issue #118 — at Anmeldefrist 0 the Anmeldung closes with the start, not at midnight. */
    @Test
    void atAnmeldefristZero_itAcceptsElternBuchungenUntilShortlyBeforeTheStart() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(0));

      assertThat(sprechtag.acceptsElternBuchungen(DATE.atTime(13, 59))).isTrue();
    }

    /** Issue #118 — otherwise a Buchung for a Slot at 14:15 could be made at 14:30. */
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

    /**
     * Even after the end time — until the daily job sets it abgeschlossen, it stays "Anmeldung
     * beendet".
     */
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

    /** Extending the Anmeldung if too few have signed up. */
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

    /** `ABDECKUNG.md` line 91 — veröffentlicht too early, no Buchung yet. */
    @Test
    void revertToEntwurfWithoutBuchung_isAllowed() {
      Sprechtag sprechtag = veroeffentlicht();

      sprechtag.revertToEntwurf(false);

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.ENTWURF);
    }

    /** `ABDECKUNG.md` line 92 — back to Entwurf although a Buchung was made. */
    @Test
    void revertToEntwurfWithBuchung_refersToTheAbsage() {
      Sprechtag sprechtag = veroeffentlicht();

      assertThatThrownBy(() -> sprechtag.revertToEntwurf(true))
          .isInstanceOf(SprechtagHasBuchungenException.class)
          .hasMessageContaining("absagen");

      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    }

    @Test
    void entwurfCannotBeReverted() {
      Sprechtag sprechtag = entwurf();

      assertThatThrownBy(() -> sprechtag.revertToEntwurf(false))
          .isInstanceOf(StatusTransitionException.class);
    }
  }

  /**
   * `ABDECKUNG.md` line 431 — the Sprechtag becomes abgeschlossen by itself after its end time has
   * passed.
   */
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
     * Before the end time there is no Abschluss — and because there is no Abschluss by hand, no
     * other way there either (#166).
     */
    @Test
    void onTheDayItselfBeforeTheEndTime_staysVeroeffentlicht() {
      Sprechtag sprechtag = veroeffentlicht();

      boolean abgeschlossen = sprechtag.abschliessenIfPast(DATE.atTime(14, 59));

      assertThat(abgeschlossen).isFalse();
      assertThat(sprechtag.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    }

    /** The read model may be outdated — what is no longer veröffentlicht is skipped by the job. */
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
   * `ABDECKUNG.md` lines 433–434 — the Aufbewahrungsfrist runs from the end time, not from the
   * change of status, and also applies to the abgesagter Sprechtag (Issue #126).
   */
  @Nested
  class Anonymisierung {

    private final Aufbewahrungsfrist aufbewahrungsfrist = Aufbewahrungsfrist.ofDays(30);

    /** End time 20.07. 15:00 — the Aufbewahrungsfrist ends on 19.08. at 15:00. */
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

    /** The Aufbewahrungsfrist hangs on the end time — an abgesagter Sprechtag has one too. */
    @Test
    void abgesagterSprechtagIsAnonymisiertToo() {
      Sprechtag sprechtag = veroeffentlicht();
      sprechtag.absagen();

      assertThat(sprechtag.isAnonymisierungDue(aufbewahrungsfrist, afterExpiry)).isTrue();
    }

    /** Whether the Abschluss run failed to happen once plays no role. */
    @Test
    void stillVeroeffentlichterSprechtagIsAnonymisiertToo() {
      assertThat(veroeffentlicht().isAnonymisierungDue(aufbewahrungsfrist, afterExpiry)).isTrue();
    }

    /**
     * An Entwurf has never carried Buchungen — and stays changeable: a remark on it would survive a
     * new date and would later keep the run away from real Buchungen.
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
     * The day the Sprechtag list names as the last one (Issue #128): at its start the
     * Aufbewahrungsfrist is still running — a nightly run in this night leaves the data in place —,
     * at the start of the following day it has passed.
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

    /** `ABDECKUNG.md` line 96 — a remaining Slot that no longer fully fits is dropped. */
    @Test
    void remainingSlotThatNoLongerFullyFitsIsDropped() {
      Sprechtag sprechtag = entwurf();
      sprechtag.defineRahmen(
          DATE,
          new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(14, 50)),
          Slotdauer.ofMinutes(20),
          List.of(KLASSE_5A));

      // 14:00 and 14:20 fit; 14:40 + 20 = 15:00 lies behind 14:50.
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

    /** Stored relatively, the Anmeldefrist is right for any new date — no copy dead on arrival. */
    @Test
    void copyTakesOverTheAnmeldefrist() {
      Sprechtag original = entwurf();
      original.changeAnmeldefrist(Anmeldefrist.ofDays(4));

      Sprechtag copy = original.duplicate();

      assertThat(copy.anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(4));
    }
  }

  /** `ABDECKUNG.md`, Phase 6 — Löschen cleans up mistakes, it makes no evidence disappear. */
  @Nested
  class Loeschen {

    @Test
    void entwurfCanBeGeloescht() {
      assertThatCode(() -> entwurf().requireLoeschbar()).doesNotThrowAnyException();
    }

    /**
     * The way back only succeeds without a Buchung — after that it is an Entwurf like any other.
     */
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

    /** `ABDECKUNG.md` line 95 — an empty Slotdauer does not get through in the first place. */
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
