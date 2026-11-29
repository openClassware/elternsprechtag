package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.Aufbewahrungsfrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.Schulkontakt;
import de.openclassware.elternsprechtag.sprechtag.domain.Slotdauer;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Zeitfenster;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * The same question as in {@code TerminePersistenceAdapterTest}, for the second aggregate: does
 * Spring Data JDBC carry the Sprechtag together with its child rows?
 *
 * <p>The list of participants is a {@code Set} child relation <b>without an id of its own</b> —
 * unlike the Buchung at the Termin. When saving, Spring Data JDBC rewrites it (delete and insert);
 * that exactly the selected Klassen are left in doing so and the primary key from V5 does not get
 * in the way is proven here instead of assumed.
 *
 * <p>Checked as well: the optimistic locking at the root — and the case in which it would tip over
 * if the version of an existing row stood at 0. Spring Data JDBC would then take it for new and
 * write an INSERT instead of an UPDATE (see migration V5).
 */
@DataJdbcTest
// Test against the configured Postgres instead of a substituted database — mapping, child rows and
// locking should run against the same schema as in operation.
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import(SprechtagePersistenceAdapter.class)
class SprechtagePersistenceAdapterTest {

  private static final LocalDate DATE = LocalDate.of(2026, 7, 20);
  private static final Zeitfenster AFTERNOON =
      new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(15, 0));

  @Autowired private SprechtagePersistenceAdapter sprechtage;
  @Autowired private JdbcTemplate jdbc;

  private KlasseId klasse5a;
  private KlasseId klasse7b;

  /**
   * Foreign key backdrop by SQL instead of through the fixtures of the use case seam: this test
   * deliberately knows only the persistence adapter, not half the application.
   */
  @BeforeEach
  void stammdaten() {
    jdbc.update("delete from sprechtage_klassen");
    jdbc.update("delete from termin");
    jdbc.update("delete from sprechtage");
    jdbc.update("delete from klassen");
    klasse5a = KlasseId.of(persistKlasse("5a"));
    klasse7b = KlasseId.of(persistKlasse("7b"));
  }

  private UUID persistKlasse(String name) {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into klassen (id, name) values (?, ?)", id, name);
    return id;
  }

  private Sprechtag entwurf(KlasseId... klassen) {
    return Sprechtag.createEntwurf(
        "Frühling",
        "Aula",
        "Bitte pünktlich",
        Schulkontakt.of("Sekretariat, Tel. 0123 456789"),
        DATE,
        AFTERNOON,
        Slotdauer.ofMinutes(15),
        List.of(klassen),
        ErinnerungLeadTime.KEINE,
        Anmeldefrist.DEFAULT);
  }

  @Test
  void savesAndLoadsTheWholeAggregate() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);

    sprechtage.save(sprechtag);

    Sprechtag loaded = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(loaded.title()).isEqualTo("Frühling");
    assertThat(loaded.location()).isEqualTo("Aula");
    assertThat(loaded.description()).isEqualTo("Bitte pünktlich");
    assertThat(loaded.schulkontakt()).isEqualTo(sprechtag.schulkontakt());
    assertThat(loaded.accessToken()).isEqualTo(sprechtag.accessToken());
    assertThat(loaded.date()).isEqualTo(DATE);
    assertThat(loaded.zeitfenster()).isEqualTo(AFTERNOON);
    assertThat(loaded.slotdauer()).isEqualTo(Slotdauer.ofMinutes(15));
    assertThat(loaded.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(loaded.klassen()).containsExactlyInAnyOrder(klasse5a, klasse7b);
    assertThat(loaded.anonymisiertAm()).isEmpty();
  }

  /** Issue #126: the remark of the Anonymisierung survives saving and loading. */
  @Test
  void anonymisiertAm_survivesSavingAndLoading() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.veroeffentlichen();
    sprechtag.absagen();
    LocalDateTime now = DATE.plusDays(31).atTime(3, 0);
    sprechtag.recordAnonymisierung(Aufbewahrungsfrist.ofDays(30), now);

    sprechtage.save(sprechtag);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().anonymisiertAm()).contains(now);
  }

  /**
   * A test of its own instead of an assertion in {@link #savesAndLoadsTheWholeAggregate()}: the
   * default value {@code KEINE} there would not uncover a wrong column name, a wrong enum
   * conversion or a check constraint that is too narrow.
   */
  @Test
  void erinnerungLeadTimeIsSavedToo() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.changeErinnerungLeadTime(ErinnerungLeadTime.ZWEI_TAGE);

    sprechtage.save(sprechtag);

    Sprechtag loaded = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(loaded.erinnerungLeadTime()).isEqualTo(ErinnerungLeadTime.ZWEI_TAGE);
  }

  /**
   * A test of its own for the same reason: the default value 1 would not uncover a mapping error.
   */
  @Test
  void anmeldefristIsSavedToo() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(28));

    sprechtage.save(sprechtag);

    Sprechtag loaded = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(loaded.anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(28));
  }

  /** The range 0–28 also applies past the aggregate — for a script or a database client. */
  @Test
  void databaseRejectsAnAnmeldefristOutsideTheRange() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    assertThatThrownBy(
            () ->
                jdbc.update(
                    "update sprechtage set anmeldefrist_tage = 29 where id = ?",
                    sprechtag.id().value()))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("sprechtage_anmeldefrist_tage_check");
  }

  @Test
  void locationAndDescriptionMayBeMissing() {
    Sprechtag sprechtag =
        Sprechtag.createEntwurf(
            "Ohne Angaben",
            null,
            null,
            Schulkontakt.of("Sekretariat"),
            DATE,
            AFTERNOON,
            Slotdauer.ofMinutes(15),
            List.of(klasse5a),
            ErinnerungLeadTime.KEINE,
            Anmeldefrist.DEFAULT);

    sprechtage.save(sprechtag);

    Sprechtag loaded = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(loaded.location()).isNull();
    assertThat(loaded.description()).isNull();
  }

  /** The list of participants is rewritten when saving — exactly the new selection remains. */
  @Test
  void changedListOfKlassenReplacesTheOldOne() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);
    sprechtage.save(sprechtag);

    Sprechtag reloadedSprechtag = sprechtage.load(sprechtag.id()).orElseThrow();
    reloadedSprechtag.defineRahmen(
        DATE, AFTERNOON, Slotdauer.ofMinutes(15), List.of(klasse7b));
    sprechtage.save(reloadedSprechtag);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().klassen()).containsExactly(klasse7b);
    assertThat(jdbc.queryForObject("select count(*) from sprechtage_klassen", Long.class))
        .as("no dead entries in the link table")
        .isEqualTo(1);
  }

  @Test
  void findsTheSprechtagByItsAccessToken() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag loaded = sprechtage.loadByAccessToken(sprechtag.accessToken()).orElseThrow();

    assertThat(loaded.id()).isEqualTo(sprechtag.id());
    assertThat(loaded.klassen()).as("a whole aggregate by this way, too").hasSize(1);
  }

  @Test
  void unknownTokenReturnsNothing() {
    assertThat(sprechtage.loadByAccessToken(AccessToken.generate())).isEmpty();
  }

  @Test
  void unknownIdReturnsNothing() {
    assertThat(sprechtage.load(SprechtagId.generate())).isEmpty();
  }

  /**
   * The first INSERT raises the version to 1. That is the assurance on which migration V5 builds
   * when it sets existing rows to 1 instead of 0.
   */
  @Test
  void versionStartsAtOneAfterSaving() {
    Sprechtag sprechtag = entwurf(klasse5a);
    assertThat(sprechtag.version()).isZero();

    sprechtage.save(sprechtag);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().version()).isEqualTo(1L);
  }

  /**
   * An aggregate is used up after saving: it still carries the old version, the database has long
   * had the new one. A second {@code save} of the same instance therefore reports a conflict even
   * if nobody got in between.
   *
   * <p>With a freshly created Sprechtag the version of the instance still stands at 0 — Spring Data
   * JDBC therefore takes it for new and issues a second INSERT on the same id. So here the database
   * reports the conflict as a duplicate key and not as a version conflict; the latter is shown by
   * {@link #twoWindowsOnTheSameSprechtag_theSecondWriteFails()} at the loaded aggregate.
   */
  @Test
  void savingTheSameInstanceTwiceReportsAConflict() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    assertThatThrownBy(() -> sprechtage.save(sprechtag))
        .as("used-up aggregate, version 0 — INSERT on an id that already exists")
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void twoWindowsOnTheSameSprechtag_theSecondWriteFails() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag windowA = sprechtage.load(sprechtag.id()).orElseThrow();
    Sprechtag windowB = sprechtage.load(sprechtag.id()).orElseThrow();

    windowA.veroeffentlichen();
    sprechtage.save(windowA);

    windowB.changeDetails(
        "Anderer Titel",
        null,
        null,
        Schulkontakt.of("Sekretariat"));
    assertThatThrownBy(() -> sprechtage.save(windowB))
        .isInstanceOf(OptimisticLockingFailureException.class);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  /** Issue #132: deleting takes the list of participants along — it belongs to the aggregate. */
  @Test
  void deletesTheWholeAggregateIncludingKlassen() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);
    sprechtage.save(sprechtag);

    sprechtage.delete(sprechtage.load(sprechtag.id()).orElseThrow());

    assertThat(sprechtage.load(sprechtag.id())).isEmpty();
    assertThat(jdbc.queryForObject("select count(*) from sprechtage_klassen", Long.class))
        .isZero();
  }

  /**
   * Deleting happens against the loaded version: what another window has set veröffentlicht in the
   * meantime stays. With {@code deleteById} instead of {@code delete(entity)} this test would fail.
   */
  @Test
  void twoWindowsOnTheSameSprechtag_deletingAfterVeroeffentlichenFails() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag windowA = sprechtage.load(sprechtag.id()).orElseThrow();
    Sprechtag windowB = sprechtage.load(sprechtag.id()).orElseThrow();

    windowA.veroeffentlichen();
    sprechtage.save(windowA);

    assertThatThrownBy(() -> sprechtage.delete(windowB))
        .isInstanceOf(OptimisticLockingFailureException.class);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }
}
