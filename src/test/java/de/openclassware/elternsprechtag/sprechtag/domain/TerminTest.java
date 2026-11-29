package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The core rule <em>one Slot, at most one active Buchung</em> — without a Spring context and
 * without a database. That this works is the actual gain of the aggregate: the most important rule
 * of the application so far hung on a {@code @SpringBootTest} with a running Postgres.
 */
class TerminTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 7, 20, 14, 0);
  private static final String EMAIL = "anonym@schule.example";

  private final LehrkraftId lehrkraft = LehrkraftId.generate();
  private final SprechtagId sprechtag = SprechtagId.generate();

  private Termin buchbarerTermin() {
    return Termin.create(
        sprechtag, lehrkraft, new TimeRange(NOW, NOW.plusMinutes(15)));
  }

  private Familie familie(String name) {
    return new Familie("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  private Buchungsziel buchungsziel() {
    return new Buchungsziel(
        LehrauftragId.generate(), lehrkraft, "Anna Berg", "BER", "5a", "Deutsch");
  }

  @Test
  void newTermin_isBuchbar() {
    assertThat(buchbarerTermin().isBuchbar()).isTrue();
  }

  @Test
  void buchen_createsActiveBuchung() {
    Termin termin = buchbarerTermin();

    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), NOW);

    assertThat(termin.activeBuchung()).isPresent();
    assertThat(termin.activeBuchung().orElseThrow().id()).isEqualTo(id);
    assertThat(termin.isBuchbar()).isFalse();
  }

  @Test
  void buchen_secondBuchung_isRejected() {
    Termin termin = buchbarerTermin();
    termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    assertThatThrownBy(() -> termin.buchen(familie("schmidt"), buchungsziel(), null, NOW))
        .isInstanceOf(TerminVergebenException.class);
    assertThat(termin.buchungen()).hasSize(1);
  }

  @Test
  void buchen_afterStorno_possibleAgain() {
    Termin termin = buchbarerTermin();
    BuchungId first = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.stornieren(first);

    assertThat(termin.isBuchbar()).isTrue();
    BuchungId second = termin.buchen(familie("schmidt"), buchungsziel(), null, NOW);

    // The stornierte Buchung stays — over time the Slot carries several, one is active.
    assertThat(termin.buchungen()).hasSize(2);
    assertThat(termin.activeBuchung().orElseThrow().id()).isEqualTo(second);
  }

  @Test
  void buchen_entfallenerTermin_isRejected() {
    Termin termin = buchbarerTermin();
    termin.markEntfallen();

    assertThatThrownBy(() -> termin.buchen(familie("mueller"), buchungsziel(), null, NOW))
        .isInstanceOf(TerminEntfallenException.class);
    assertThat(termin.isBuchbar()).isFalse();
  }

  @Test
  void markEntfallen_withActiveBuchung_stornierenAndRaisesBothDomainEvents() {
    Termin termin = buchbarerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.pullDomainEvents();

    boolean changed = termin.markEntfallen();

    assertThat(changed).isTrue();
    assertThat(termin.availability()).isEqualTo(Availability.ENTFAELLT);
    assertThat(termin.isBuchbar()).isFalse();
    assertThat(termin.buchungen())
        .singleElement()
        .satisfies(b -> assertThat(b.status()).isEqualTo(BuchungStatus.STORNIERT));
    assertThat(termin.pullDomainEvents())
        .containsExactly(
            new BuchungStorniert(termin.id(), buchung), new TerminEntfallen(termin.id()));
  }

  @Test
  void markEntfallen_withoutBuchung_raisesOnlyTerminEntfallen() {
    Termin termin = buchbarerTermin();

    boolean changed = termin.markEntfallen();

    assertThat(changed).isTrue();
    assertThat(termin.availability()).isEqualTo(Availability.ENTFAELLT);
    assertThat(termin.pullDomainEvents()).containsExactly(new TerminEntfallen(termin.id()));
  }

  @Test
  void markEntfallen_alreadyEntfallen_reportsNoFurtherChange() {
    Termin termin = buchbarerTermin();
    termin.markEntfallen();
    termin.pullDomainEvents();

    boolean changed = termin.markEntfallen();

    assertThat(changed).isFalse();
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  @Test
  void markEntfallen_afterStorno_isPossibleAgain() {
    Termin termin = buchbarerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.stornieren(buchung);

    termin.markEntfallen();

    assertThat(termin.availability()).isEqualTo(Availability.ENTFAELLT);
    assertThat(termin.isBuchbar()).isFalse();
  }

  @Test
  void buchen_buchungszielWithForeignLehrkraft_isRejected() {
    Termin termin = buchbarerTermin();
    Buchungsziel foreign =
        new Buchungsziel(
            LehrauftragId.generate(), LehrkraftId.generate(), "Bob Klein", "KLE", "5a", "Mathe");

    assertThatThrownBy(() -> termin.buchen(familie("mueller"), foreign, null, NOW))
        .isInstanceOf(ForeignLehrkraftException.class)
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void buchen_raisesBuchungCreated() {
    Termin termin = buchbarerTermin();

    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    assertThat(termin.pullDomainEvents())
        .containsExactly(new BuchungCreated(termin.id(), id));
  }

  @Test
  void pullDomainEvents_emptiesTheBuffer() {
    Termin termin = buchbarerTermin();
    termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    assertThat(termin.pullDomainEvents()).hasSize(1);
    // Pulling twice must not confirm twice.
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  @Test
  void stornieren_raisesBuchungStorniert_onlyTheFirstTime() {
    Termin termin = buchbarerTermin();
    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.pullDomainEvents();

    termin.stornieren(id);
    assertThat(termin.pullDomainEvents()).containsExactly(new BuchungStorniert(termin.id(), id));

    termin.stornieren(id);
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  @Test
  void stornieren_foreignBuchung_isRejected() {
    Termin termin = buchbarerTermin();

    assertThatThrownBy(() -> termin.stornieren(BuchungId.generate()))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  @Test
  void buchungen_areNotModifiableFromOutside() {
    Termin termin = buchbarerTermin();
    termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    assertThatThrownBy(() -> termin.buchungen().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void notiz_longerThan500Chars_isRejected() {
    assertThatThrownBy(() -> new Notiz("x".repeat(Notiz.MAX_CHARS + 1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void notiz_fromEmptyText_isNoNotiz() {
    assertThat(Notiz.ofNullable("   ")).isEmpty();
    assertThat(Notiz.ofNullable(null)).isEmpty();
    assertThat(Notiz.ofNullable("  Anliegen  ")).contains(new Notiz("Anliegen"));
  }

  @Test
  void familie_withoutEmail_isRejected() {
    assertThatThrownBy(() -> new Familie("Eltern", "Kind", "  "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void timeRange_withoutDuration_isRejected() {
    assertThatThrownBy(() -> new TimeRange(NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void remindBuchung_marksTheActiveBuchungAndReportsAChange() {
    Termin termin = buchbarerTermin();
    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    boolean changed = termin.remindBuchung(id, NOW.plusDays(2));

    assertThat(changed).isTrue();
    assertThat(termin.activeBuchung().orElseThrow().erinnerungSentAt())
        .contains(NOW.plusDays(2));
  }

  @Test
  void remindBuchung_raisesBuchungReminded_onlyTheFirstTime() {
    Termin termin = buchbarerTermin();
    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.pullDomainEvents();

    termin.remindBuchung(id, NOW.plusDays(2));
    assertThat(termin.pullDomainEvents())
        .containsExactly(new BuchungReminded(termin.id(), id));

    termin.remindBuchung(id, NOW.plusDays(3));
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  @Test
  void remindBuchung_secondTime_reportsNoFurtherChange() {
    Termin termin = buchbarerTermin();
    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.remindBuchung(id, NOW.plusDays(2));

    boolean changed = termin.remindBuchung(id, NOW.plusDays(3));

    assertThat(changed).isFalse();
    // The first timestamp stays — no second dispatch overwrites it.
    assertThat(termin.activeBuchung().orElseThrow().erinnerungSentAt())
        .contains(NOW.plusDays(2));
  }

  @Test
  void remindBuchung_stornierteBuchung_reportsNoChange() {
    Termin termin = buchbarerTermin();
    BuchungId id = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.stornieren(id);

    boolean changed = termin.remindBuchung(id, NOW.plusDays(2));

    assertThat(changed).isFalse();
    assertThat(termin.buchungen()).singleElement()
        .satisfies(b -> assertThat(b.erinnerungSentAt()).isEmpty());
  }

  @Test
  void remindBuchung_foreignBuchung_isRejected() {
    Termin termin = buchbarerTermin();

    assertThatThrownBy(() -> termin.remindBuchung(BuchungId.generate(), NOW))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  /** Issue #126: all Buchungen, including stornierte — the Familie gives way to a Pseudonym. */
  @Test
  void anonymisieren_replacesFamilieAndEmptiesNotiz_forStornierteToo() {
    Termin termin = buchbarerTermin();
    BuchungId storniert =
        termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), NOW);
    termin.stornieren(storniert);
    termin.buchen(familie("schmidt"), buchungsziel(), new Notiz("Frage"), NOW);
    termin.pullDomainEvents();

    boolean changed = termin.anonymisieren(Pseudonymization.withSeed("ab12", EMAIL), NOW);

    assertThat(changed).isTrue();
    assertThat(termin.buchungen())
        .extracting(Buchung::familie)
        .containsExactly(
            new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL),
            new Familie("Eltern-ab12-002", "Schueler-ab12-002", EMAIL));
    assertThat(termin.buchungen()).allSatisfy(b -> assertThat(b.notiz()).isEmpty());
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  /**
   * The utilization is the knowledge that should stay: status, Buchungsziel and occupancy remain.
   */
  @Test
  void anonymisieren_leavesStatusBuchungszielAndOccupancy() {
    Termin termin = buchbarerTermin();
    Buchungsziel buchungsziel = buchungsziel();
    BuchungId active = termin.buchen(familie("mueller"), buchungsziel, null, NOW);
    termin.remindBuchung(active, NOW.plusDays(1));

    termin.anonymisieren(Pseudonymization.withSeed("ab12", EMAIL), NOW);

    Buchung buchung = termin.activeBuchung().orElseThrow();
    assertThat(buchung.id()).isEqualTo(active);
    assertThat(buchung.status()).isEqualTo(BuchungStatus.ZUGESAGT);
    assertThat(buchung.buchungsziel()).isEqualTo(buchungsziel);
    assertThat(buchung.createdAt()).isEqualTo(NOW);
    assertThat(buchung.erinnerungSentAt()).contains(NOW.plusDays(1));
    assertThat(termin.isBuchbar()).isFalse();
  }

  @Test
  void anonymisieren_withoutBuchung_changesNothing() {
    assertThat(buchbarerTermin().anonymisieren(Pseudonymization.withSeed("ab12", EMAIL), NOW))
        .isFalse();
  }

  /**
   * Issue #129: the deletion request of a Familie brings the Anonymisierung forward for one
   * Buchung.
   */
  @Test
  void angabenEntfernen_stornierteBuchung_replacesFamilieAndRecordsTheTimestamp() {
    Termin termin = buchbarerTermin();
    BuchungId storniert =
        termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), NOW);
    termin.stornieren(storniert);
    termin.pullDomainEvents();

    boolean changed =
        termin.angabenEntfernen(
            storniert, Pseudonymization.withSeed("ab12", EMAIL), NOW.plusDays(2), true);

    assertThat(changed).isTrue();
    Buchung buchung = termin.buchungen().getFirst();
    assertThat(buchung.familie()).isEqualTo(new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL));
    assertThat(buchung.notiz()).isEmpty();
    assertThat(buchung.status()).isEqualTo(BuchungStatus.STORNIERT);
    assertThat(buchung.anonymisiertAm()).contains(NOW.plusDays(2));
    assertThat(termin.pullDomainEvents()).isEmpty();
  }

  /** Before the Sprechtag it would mean a ghost Termin: first stornieren, then entfernen. */
  @Test
  void angabenEntfernen_activeBuchungAtVeroeffentlichterSprechtag_isRejected() {
    Termin termin = buchbarerTermin();
    BuchungId active =
        termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), NOW);

    assertThatThrownBy(
            () ->
                termin.angabenEntfernen(
                    active, Pseudonymization.withSeed("ab12", EMAIL), NOW, true))
        .isInstanceOf(BuchungStillActiveException.class);
    Buchung buchung = termin.activeBuchung().orElseThrow();
    assertThat(buchung.familie()).isEqualTo(familie("mueller"));
    assertThat(buchung.notiz()).contains(new Notiz("Anliegen"));
    assertThat(buchung.anonymisiertAm()).isEmpty();
  }

  /** After the Sprechtag the Zusage stays — the occupancy is the knowledge that should stay. */
  @Test
  void angabenEntfernen_activeBuchungAfterTheSprechtag_staysVergeben() {
    Termin termin = buchbarerTermin();
    BuchungId active = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);

    termin.angabenEntfernen(active, Pseudonymization.withSeed("ab12", EMAIL), NOW, false);

    Buchung buchung = termin.activeBuchung().orElseThrow();
    assertThat(buchung.id()).isEqualTo(active);
    assertThat(buchung.familie()).isEqualTo(new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL));
    assertThat(buchung.anonymisiertAm()).contains(NOW);
    assertThat(termin.isBuchbar()).isFalse();
  }

  /**
   * The second click from an old tab: silent, without an error, and the first point in time stays.
   */
  @Test
  void angabenEntfernen_secondTime_changesNothingMore() {
    Termin termin = buchbarerTermin();
    BuchungId active = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.angabenEntfernen(active, Pseudonymization.withSeed("ab12", EMAIL), NOW, false);

    boolean changed =
        termin.angabenEntfernen(
            active, Pseudonymization.withSeed("cd34", EMAIL), NOW.plusDays(1), false);

    assertThat(changed).isFalse();
    Buchung buchung = termin.activeBuchung().orElseThrow();
    assertThat(buchung.familie().elternName()).isEqualTo("Eltern-ab12-001");
    assertThat(buchung.anonymisiertAm()).contains(NOW);
  }

  @Test
  void angabenEntfernen_foreignBuchung_isRejected() {
    Termin termin = buchbarerTermin();

    assertThatThrownBy(
            () ->
                termin.angabenEntfernen(
                    BuchungId.generate(), Pseudonymization.withSeed("ab12", EMAIL), NOW, false))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  /** The nightly run records at every Buchung; one entfernt earlier keeps its point in time. */
  @Test
  void anonymisieren_recordsTheTimestamp_andKeepsAnEarlierOne() {
    Termin termin = buchbarerTermin();
    BuchungId earlier = termin.buchen(familie("mueller"), buchungsziel(), null, NOW);
    termin.stornieren(earlier);
    termin.angabenEntfernen(earlier, Pseudonymization.withSeed("ab12", EMAIL), NOW, true);
    termin.buchen(familie("schmidt"), buchungsziel(), null, NOW);

    termin.anonymisieren(Pseudonymization.withSeed("cd34", EMAIL), NOW.plusDays(31));

    assertThat(termin.buchungen())
        .extracting(Buchung::anonymisiertAm)
        .containsExactly(Optional.of(NOW), Optional.of(NOW.plusDays(31)));
  }
}
