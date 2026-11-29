package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries.LehrauftragData;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Die Persistenz des Schulorganisations-Kontexts: die vier Aggregate über ihre Ports und den
 * Query-Port daneben.
 *
 * <p>Die Fragen sind dieselben wie bei den Aggregaten der ersten beiden Scheiben — trägt das
 * Mapping hin und zurück, greift das optimistische Sperren, hält die Datenbank die Regel, die das
 * Aggregat bewusst nicht hält. Die letzte ist hier die eigentliche: Die Eindeutigkeit je (Lehrkraft,
 * Klasse, Fach) steht <b>nur</b> als Constraint in V6, und was nur in der Datenbank steht, ist genau
 * das, was ein Test beweisen muss.
 */
@DataJdbcTest
// Gegen die konfigurierte Postgres testen statt gegen eine untergeschobene Datenbank — Mapping und
// Constraints sollen gegen dasselbe Schema laufen wie im Betrieb.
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
   * Der erste INSERT hebt die Version von 0 auf 1. Daran hängt mehr als eine Zahl: Spring Data JDBC
   * leitet „ist die Zeile neu?" aus {@code version == 0} ab — bliebe sie stehen, liefe das zweite
   * Speichern in einen INSERT und damit in den Primärschlüssel (siehe V6).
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
    Lehrauftrag auftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");

    Lehrauftrag loaded = stammdaten.load(auftrag.id()).orElseThrow();

    assertThat(loaded.lehrkraft()).isEqualTo(auftrag.lehrkraft());
    assertThat(loaded.klasse()).isEqualTo(auftrag.klasse());
    assertThat(loaded.fach()).isEqualTo(auftrag.fach());
  }

  /** Die Regel, die das Aggregat bewusst nicht kennt — hier steht sie auf dem Prüfstand. */
  @Test
  void sameTripleCannotBeErteiltTwice() {
    Lehrauftrag auftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");

    Lehrauftrag duplicate =
        Lehrauftrag.erteilen(auftrag.lehrkraft(), auftrag.klasse(), auftrag.fach());

    assertThatThrownBy(() -> stammdaten.save(duplicate))
        .isInstanceOf(DuplicateKeyException.class);
  }

  /**
   * Die Gegenprobe, und der Grund für den Teil-Index: Klassennamen wiederholen sich jedes Jahr.
   * Spannte die Eindeutigkeit über alle Zeilen, wäre „Berg unterrichtet Deutsch in der 5a" nach dem
   * ersten Stilllegen für immer verbrannt — und aus dem Stilllegen führt bewusst kein Weg zurück.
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
   * Stillgelegt heißt „nimmt an nichts Neuem mehr teil" — und zwar unabhängig davon, welcher der
   * vier beteiligten Datensätze stillgelegt wurde.
   */
  @Test
  void stillgelegteLehrkraftIsNoLongerSelectable() {
    Lehrauftrag auftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");
    Lehrkraft berg = stammdaten.load(auftrag.lehrkraft()).orElseThrow();
    berg.stilllegen();
    stammdaten.save(berg);

    assertThat(queries.lehrauftraegeByKlasse(auftrag.klasse().value())).isEmpty();
  }

  /**
   * Der Gegenfall, und der wichtigere: Eine Buchung beruft sich auf ihren Lehrauftrag. Verschwände
   * er mit dem Stilllegen aus der Einzelabfrage, wäre die Auswertung des letzten Schuljahrs nicht
   * mehr lesbar.
   */
  @Test
  void stillgelegterLehrauftragStaysIndividuallyAvailable() {
    Lehrauftrag auftrag = lehrauftragErteilen("Anna", "Berg", "BER", "5a", "Deutsch", "D");
    Lehrauftrag loaded = stammdaten.load(auftrag.id()).orElseThrow();
    loaded.stilllegen();
    stammdaten.save(loaded);

    assertThat(queries.lehrauftrag(auftrag.id().value()))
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
    Lehrauftrag auftrag = Lehrauftrag.erteilen(lehrkraft.id(), klasse.id(), fach.id());
    stammdaten.save(auftrag);
    return auftrag;
  }
}
