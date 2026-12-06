package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries.LehrauftragData;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * The persistence of the Schulorganisation context: the four aggregates through their ports and the
 * query port next to them.
 *
 * <p>The questions are the same as for the aggregates of the first two slices — does the mapping
 * hold there and back, does the optimistic lock take effect, does the database keep the rule the
 * aggregate deliberately does not keep. The last one is the real one here: the uniqueness per
 * (Lehrkraft, Klasse, Fach) stands <b>only</b> as a constraint in V6, and what stands only in the
 * database is exactly what a test has to prove.
 */
@DataJdbcTest
// Test against the configured Postgres instead of a substituted database — mapping and constraints
// should run against the same schema as in operation.
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import({StammdatenPersistenceAdapter.class, StammdatenQueriesJdbcAdapter.class})
class StammdatenPersistenceTest {

  @Autowired private StammdatenPersistenceAdapter stammdaten;
  @Autowired private StammdatenQueriesJdbcAdapter queries;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void deleteStammdaten() {
    jdbc.update("delete from zustellungen");
    jdbc.update("delete from buchungen");
    jdbc.update("delete from termin");
    jdbc.update("delete from sprechtage_klassen");
    jdbc.update("delete from lehrauftrag");
    jdbc.update("delete from klassen");
    jdbc.update("delete from faecher");
    jdbc.update("delete from lehrer");
  }

  @Test
  void lehrkraftComesBackUnchanged() {
    Lehrkraft berg = Lehrkraft.create("Anna", "Berg", "BER");
    stammdaten.save(berg);

    Lehrkraft loaded = stammdaten.load(berg.id()).orElseThrow();

    assertThat(loaded.id()).isEqualTo(berg.id());
    assertThat(loaded.firstName()).isEqualTo("Anna");
    assertThat(loaded.lastName()).isEqualTo("Berg");
    assertThat(loaded.kuerzel()).isEqualTo("BER");
    assertThat(loaded.isStillgelegt()).isFalse();
  }

  /**
   * The first INSERT raises the version from 0 to 1. More than a number hangs on that: Spring Data
   * JDBC derives "is the row new?" from {@code version == 0} — if it stayed put, the second save
   * would run into an INSERT and thereby into the primary key (see V6).
   */
  @Test
  void savingRaisesTheVersion() {
    Lehrkraft berg = Lehrkraft.create("Anna", "Berg", "BER");
    assertThat(berg.version()).isZero();

    stammdaten.save(berg);

    assertThat(stammdaten.load(berg.id()).orElseThrow().version()).isEqualTo(1L);
  }

  @Test
  void secondWindowWithOlderStateDoesNotWrite() {
    Lehrkraft berg = Lehrkraft.create("Anna", "Berg", "BER");
    stammdaten.save(berg);

    Lehrkraft oneWindow = stammdaten.load(berg.id()).orElseThrow();
    Lehrkraft otherWindow = stammdaten.load(berg.id()).orElseThrow();
    oneWindow.rename("Anna", "Berg-Adler", "BEA");
    stammdaten.save(oneWindow);

    otherWindow.rename("Anna", "Adler", "ADL");
    assertThatThrownBy(() -> stammdaten.save(otherWindow))
        .isInstanceOf(OptimisticLockingFailureException.class);

    assertThat(stammdaten.load(berg.id()).orElseThrow().lastName()).isEqualTo("Berg-Adler");
  }

  @Test
  void stillgelegtesStammdatumStaysStillgelegt() {
    Klasse klasse = Klasse.create("5a");
    stammdaten.save(klasse);

    Klasse loaded = stammdaten.load(klasse.id()).orElseThrow();
    loaded.stilllegen();
    stammdaten.save(loaded);

    assertThat(stammdaten.load(klasse.id()).orElseThrow().isStillgelegt()).isTrue();
  }

  @Test
  void fachKeepsItsKuerzelInColumnShortName() {
    Fach deutsch = Fach.create("Deutsch", "D");
    stammdaten.save(deutsch);

    assertThat(stammdaten.load(deutsch.id()).orElseThrow().kuerzel()).isEqualTo("D");
    assertThat(jdbc.queryForObject("select short_name from faecher where id = ?", String.class, deutsch.id().value()))
        .isEqualTo("D");
  }

  @Test
  void lehrauftragComesBackWithItsThreeReferences() {
    Lehrauftrag lehrauftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");

    Lehrauftrag loaded = stammdaten.load(lehrauftrag.id()).orElseThrow();

    assertThat(loaded.lehrkraft()).isEqualTo(lehrauftrag.lehrkraft());
    assertThat(loaded.klasse()).isEqualTo(lehrauftrag.klasse());
    assertThat(loaded.fach()).isEqualTo(lehrauftrag.fach());
  }

  /** The rule the aggregate deliberately does not know — here it is put to the test. */
  @Test
  void sameTripleCannotBeErteiltTwice() {
    Lehrauftrag lehrauftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");

    Lehrauftrag duplicate =
        Lehrauftrag.erteilen(lehrauftrag.lehrkraft(), lehrauftrag.klasse(), lehrauftrag.fach());

    assertThatThrownBy(() -> stammdaten.save(duplicate))
        .isInstanceOf(DuplicateStammdatumException.class)
        .extracting(e -> ((DuplicateStammdatumException) e).merkmal())
        .isEqualTo(Merkmal.LEHRAUFTRAG);
  }

  /**
   * The cross-check, and the reason for the partial index: names of Klassen repeat every year. If
   * the uniqueness spanned all rows, "Berg teaches Deutsch in the 5a" would be burned forever after
   * the first Stilllegen — and deliberately no way leads back out of Stilllegen.
   */
  @Test
  void sameTripleCanBeErteiltAgainAfterStilllegen() {
    Lehrauftrag previousYear = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");
    Lehrauftrag toStilllegen = stammdaten.load(previousYear.id()).orElseThrow();
    toStilllegen.stilllegen();
    stammdaten.save(toStilllegen);

    Lehrauftrag newYear =
        Lehrauftrag.erteilen(previousYear.lehrkraft(), previousYear.klasse(), previousYear.fach());
    stammdaten.save(newYear);

    assertThat(queries.lehrauftraegeByKlasse(previousYear.klasse().value()))
        .extracting(LehrauftragData::id)
        .containsExactly(newYear.id().value());
  }

  @Test
  void lehrauftraegeOfAKlasseAreSortedByFachName() {
    Klasse klasse = Klasse.create("5a");
    stammdaten.save(klasse);
    Lehrkraft berg = Lehrkraft.create("Anna", "Berg", "BER");
    stammdaten.save(berg);
    Fach mathe = Fach.create("Mathematik", "M");
    stammdaten.save(mathe);
    Fach deutsch = Fach.create("Deutsch", "D");
    stammdaten.save(deutsch);
    stammdaten.save(Lehrauftrag.erteilen(berg.id(), klasse.id(), mathe.id()));
    stammdaten.save(Lehrauftrag.erteilen(berg.id(), klasse.id(), deutsch.id()));

    assertThat(queries.lehrauftraegeByKlasse(klasse.id().value()))
        .extracting(LehrauftragData::fach)
        .containsExactly("Deutsch", "Mathematik");
  }

  /**
   * Stillgelegt means "takes part in nothing new any more" — regardless of which of the four
   * records involved was stillgelegt.
   */
  @Test
  void stillgelegteLehrkraftIsNoLongerSelectable() {
    Lehrauftrag lehrauftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");
    Lehrkraft berg = stammdaten.load(lehrauftrag.lehrkraft()).orElseThrow();
    berg.stilllegen();
    stammdaten.save(berg);

    assertThat(queries.lehrauftraegeByKlasse(lehrauftrag.klasse().value())).isEmpty();
  }

  /**
   * The opposite case, and the more important one: a Buchung refers to its Lehrauftrag. If it
   * disappeared from the single query with Stilllegen, the Auswertung of the last school year would
   * no longer be readable.
   */
  @Test
  void stillgelegterLehrauftragStaysIndividuallyAvailable() {
    Lehrauftrag lehrauftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");
    Lehrauftrag loaded = stammdaten.load(lehrauftrag.id()).orElseThrow();
    loaded.stilllegen();
    stammdaten.save(loaded);

    assertThat(queries.lehrauftrag(lehrauftrag.id().value()))
        .hasValueSatisfying(
            data -> {
              assertThat(data.lastName()).isEqualTo("Berg");
              assertThat(data.klasse()).isEqualTo("5a");
              assertThat(data.fach()).isEqualTo("Deutsch");
            });
  }

  @Test
  void stillgelegteKlassenAreNotSelectableButStayInTheFullList() {
    Klasse klasse5a = Klasse.create("5a");
    stammdaten.save(klasse5a);
    Klasse klasse7b = Klasse.create("7b");
    stammdaten.save(klasse7b);
    Klasse toStilllegen = stammdaten.load(klasse7b.id()).orElseThrow();
    toStilllegen.stilllegen();
    stammdaten.save(toStilllegen);

    assertThat(queries.activeKlassen()).extracting("name").containsExactly("5a");
    assertThat(queries.allKlassen()).extracting("name").containsExactly("5a", "7b");
  }

  @Test
  void klasseNameIsUniqueAmongTheActiveIgnoringCase() {
    stammdaten.save(Klasse.create("5a"));

    assertThatThrownBy(() -> stammdaten.save(Klasse.create("5A")))
        .isInstanceOfSatisfying(
            DuplicateStammdatumException.class,
            e -> assertThat(e.merkmal()).isEqualTo(Merkmal.KLASSE_NAME));
  }

  @Test
  void klasseNameCanBeTakenAgainAfterStilllegen() {
    Klasse old = Klasse.create("5a");
    stammdaten.save(old);
    Klasse toStilllegen = stammdaten.load(old.id()).orElseThrow();
    toStilllegen.stilllegen();
    stammdaten.save(toStilllegen);

    stammdaten.save(Klasse.create("5A"));

    assertThat(queries.activeKlassen()).extracting("name").containsExactly("5A");
  }

  @Test
  void reaktivierenFailsWhileAnActiveKlasseHasTheName() {
    Klasse old = Klasse.create("5a");
    stammdaten.save(old);
    Klasse toStilllegen = stammdaten.load(old.id()).orElseThrow();
    toStilllegen.stilllegen();
    stammdaten.save(toStilllegen);
    stammdaten.save(Klasse.create("5a"));

    Klasse stillgelegt = stammdaten.load(old.id()).orElseThrow();
    stillgelegt.reaktivieren();

    assertThatThrownBy(() -> stammdaten.save(stillgelegt))
        .isInstanceOf(DuplicateStammdatumException.class);
  }

  @Test
  void fachNameIsUniqueAmongTheActiveIgnoringCase() {
    stammdaten.save(Fach.create("Deutsch", "D"));

    assertThatThrownBy(() -> stammdaten.save(Fach.create("DEUTSCH", "X")))
        .isInstanceOfSatisfying(
            DuplicateStammdatumException.class,
            e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_NAME));
  }

  @Test
  void fachKuerzelIsUniqueAmongTheActiveIgnoringCase() {
    stammdaten.save(Fach.create("Deutsch", "D"));

    assertThatThrownBy(() -> stammdaten.save(Fach.create("Deutsch 2", "d")))
        .isInstanceOfSatisfying(
            DuplicateStammdatumException.class,
            e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_KUERZEL));
  }

  @Test
  void lehrkraftKuerzelIsUniqueAmongTheActiveIgnoringCase() {
    stammdaten.save(Lehrkraft.create("Anna", "Berg", "BER"));

    assertThatThrownBy(() -> stammdaten.save(Lehrkraft.create("Bernd", "Bergmann", "ber")))
        .isInstanceOfSatisfying(
            DuplicateStammdatumException.class,
            e -> assertThat(e.merkmal()).isEqualTo(Merkmal.LEHRKRAFT_KUERZEL));
  }

  @Test
  void reaktivierenFailsWhileAnActiveLehrkraftHasTheKuerzel() {
    Lehrkraft old = Lehrkraft.create("Anna", "Berg", "BER");
    stammdaten.save(old);
    Lehrkraft toStilllegen = stammdaten.load(old.id()).orElseThrow();
    toStilllegen.stilllegen();
    stammdaten.save(toStilllegen);
    stammdaten.save(Lehrkraft.create("Bernd", "Bergmann", "ber"));

    Lehrkraft stillgelegt = stammdaten.load(old.id()).orElseThrow();
    stillgelegt.reaktivieren();

    assertThatThrownBy(() -> stammdaten.save(stillgelegt))
        .isInstanceOfSatisfying(
            DuplicateStammdatumException.class,
            e -> assertThat(e.merkmal()).isEqualTo(Merkmal.LEHRKRAFT_KUERZEL));
  }

  @Test
  void lehrkraefteSearchIsSortedByLastNameAndTakesWildcardsLiterally() {
    stammdaten.save(Lehrkraft.create("Carl", "Zeller", "ZEL"));
    stammdaten.save(Lehrkraft.create("Anna", "Berg", "B_G"));
    Lehrkraft gone = Lehrkraft.create("Dora", "Adler", "ADL");
    gone.stilllegen();
    stammdaten.save(gone);

    assertThat(queries.searchLehrkraefte("", false)).extracting("kuerzel").containsExactly("B_G", "ZEL");
    assertThat(queries.searchLehrkraefte("", true))
        .extracting("kuerzel")
        .containsExactly("ADL", "B_G", "ZEL");
    assertThat(queries.searchLehrkraefte("_", true)).extracting("kuerzel").containsExactly("B_G");
    assertThat(queries.searchLehrkraefte("ZELL", false)).extracting("kuerzel").containsExactly("ZEL");
    assertThat(queries.lehrkraft(gone.id().value())).isPresent();
  }

  @Test
  void unknownLehrauftragIsEmpty() {
    assertThat(queries.lehrauftrag(java.util.UUID.randomUUID())).isEmpty();
  }

  private Lehrauftrag lehrauftragErteilen(
      String firstName,
      String lastName,
      String kuerzel,
      String klasseName,
      String fachName,
      String fachKuerzel) {
    Lehrkraft lehrkraft = Lehrkraft.create(firstName, lastName, kuerzel);
    stammdaten.save(lehrkraft);
    Klasse klasse = Klasse.create(klasseName);
    stammdaten.save(klasse);
    Fach fach = Fach.create(fachName, fachKuerzel);
    stammdaten.save(fach);
    Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft.id(), klasse.id(), fach.id());
    stammdaten.save(lehrauftrag);
    return lehrauftrag;
  }
}
