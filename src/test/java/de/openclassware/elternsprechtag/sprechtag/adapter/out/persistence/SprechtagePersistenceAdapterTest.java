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
 * Dieselbe Frage wie in {@code TerminePersistenceAdapterTest}, für das zweite Aggregat: Trägt Spring
 * Data JDBC den Sprechtag samt seiner Kindzeilen?
 *
 * <p>Die Teilnehmerliste ist eine {@code Set}-Kindbeziehung <b>ohne eigene Id</b> — anders als die
 * Buchung am Termin. Beim Speichern schreibt Spring Data JDBC sie neu (Delete-and-Insert); dass
 * dabei genau die gewählten Klassen übrig bleiben und der Primärschlüssel aus V5 nicht dazwischenkommt,
 * ist hier bewiesen statt angenommen.
 *
 * <p>Ebenso geprüft: das optimistische Sperren am Root — und der Fall, an dem es kippen würde, wenn
 * die Version einer Bestandszeile auf 0 stünde. Spring Data JDBC hielte sie dann für neu und
 * schriebe ein INSERT statt eines UPDATE (siehe Migration V5).
 */
@DataJdbcTest
// Gegen die konfigurierte Postgres testen statt gegen eine untergeschobene Datenbank — Mapping,
// Kindzeilen und Locking sollen gegen dasselbe Schema laufen wie im Betrieb.
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import(SprechtagePersistenceAdapter.class)
class SprechtagePersistenceAdapterTest {

  private static final LocalDate DATUM = LocalDate.of(2026, 7, 20);
  private static final Zeitfenster NACHMITTAG =
      new Zeitfenster(LocalTime.of(14, 0), LocalTime.of(15, 0));

  @Autowired private SprechtagePersistenceAdapter sprechtage;
  @Autowired private JdbcTemplate jdbc;

  private KlasseId klasse5a;
  private KlasseId klasse7b;

  /**
   * Fremdschlüssel-Kulisse per SQL statt über die Fixtures der Use-Case-Naht: Dieser Test kennt
   * bewusst nur den Persistenz-Adapter, nicht die halbe Anwendung.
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
        DATUM,
        NACHMITTAG,
        Slotdauer.ofMinutes(15),
        List.of(klassen),
        ErinnerungLeadTime.KEINE,
        Anmeldefrist.DEFAULT);
  }

  @Test
  void speichertUndLaedtDasGanzeAggregat() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);

    sprechtage.save(sprechtag);

    Sprechtag geladen = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(geladen.title()).isEqualTo("Frühling");
    assertThat(geladen.location()).isEqualTo("Aula");
    assertThat(geladen.description()).isEqualTo("Bitte pünktlich");
    assertThat(geladen.schulkontakt()).isEqualTo(sprechtag.schulkontakt());
    assertThat(geladen.accessToken()).isEqualTo(sprechtag.accessToken());
    assertThat(geladen.date()).isEqualTo(DATUM);
    assertThat(geladen.zeitfenster()).isEqualTo(NACHMITTAG);
    assertThat(geladen.slotdauer()).isEqualTo(Slotdauer.ofMinutes(15));
    assertThat(geladen.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(geladen.klassen()).containsExactlyInAnyOrder(klasse5a, klasse7b);
    assertThat(geladen.anonymisiertAm()).isEmpty();
  }

  /** Issue #126: Der Vermerk der Anonymisierung übersteht Speichern und Laden. */
  @Test
  void anonymisiertAm_uebersteht_speichernUndLaden() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.veroeffentlichen();
    sprechtag.absagen();
    LocalDateTime jetzt = DATUM.plusDays(31).atTime(3, 0);
    sprechtag.recordAnonymisierung(Aufbewahrungsfrist.ofDays(30), jetzt);

    sprechtage.save(sprechtag);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().anonymisiertAm()).contains(jetzt);
  }

  /**
   * Eigener Test statt einer Assertion in {@link #speichertUndLaedtDasGanzeAggregat()}: Der
   * Standardwert {@code KEINE} dort würde einen falschen Spaltennamen, eine falsche
   * Enum-Konvertierung oder einen zu engen Check-Constraint nicht aufdecken.
   */
  @Test
  void erinnerungsVorlaufWirdMitgespeichert() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.changeErinnerungLeadTime(ErinnerungLeadTime.ZWEI_TAGE);

    sprechtage.save(sprechtag);

    Sprechtag geladen = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(geladen.erinnerungLeadTime()).isEqualTo(ErinnerungLeadTime.ZWEI_TAGE);
  }

  /** Eigener Test aus demselben Grund: Der Standardwert 1 deckte einen Mapping-Fehler nicht auf. */
  @Test
  void anmeldefristWirdMitgespeichert() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtag.changeAnmeldefrist(Anmeldefrist.ofDays(28));

    sprechtage.save(sprechtag);

    Sprechtag geladen = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(geladen.anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(28));
  }

  /** Der Bereich 0–28 gilt auch am Aggregat vorbei — für ein Skript oder einen Datenbank-Client. */
  @Test
  void eineFristAusserhalbDesBereichsWeistDieDatenbankAb() {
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
  void ortUndBeschreibungDuerfenFehlen() {
    Sprechtag sprechtag =
        Sprechtag.createEntwurf(
            "Ohne Angaben",
            null,
            null,
            Schulkontakt.of("Sekretariat"),
            DATUM,
            NACHMITTAG,
            Slotdauer.ofMinutes(15),
            List.of(klasse5a),
            ErinnerungLeadTime.KEINE,
            Anmeldefrist.DEFAULT);

    sprechtage.save(sprechtag);

    Sprechtag geladen = sprechtage.load(sprechtag.id()).orElseThrow();
    assertThat(geladen.location()).isNull();
    assertThat(geladen.description()).isNull();
  }

  /** Die Teilnehmerliste wird beim Speichern neu geschrieben — es bleibt genau die neue Auswahl. */
  @Test
  void geaenderteKlassenlisteErsetztDieAlte() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);
    sprechtage.save(sprechtag);

    Sprechtag neuGeladen = sprechtage.load(sprechtag.id()).orElseThrow();
    neuGeladen.defineRahmen(
        DATUM, NACHMITTAG, Slotdauer.ofMinutes(15), List.of(klasse7b));
    sprechtage.save(neuGeladen);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().klassen()).containsExactly(klasse7b);
    assertThat(jdbc.queryForObject("select count(*) from sprechtage_klassen", Long.class))
        .as("keine Karteileichen in der Verknüpfungstabelle")
        .isEqualTo(1);
  }

  @Test
  void findetDenSprechtagUeberSeinZugangsToken() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag geladen = sprechtage.loadByAccessToken(sprechtag.accessToken()).orElseThrow();

    assertThat(geladen.id()).isEqualTo(sprechtag.id());
    assertThat(geladen.klassen()).as("auch über diesen Weg ein ganzes Aggregat").hasSize(1);
  }

  @Test
  void unbekanntesTokenLiefertNichts() {
    assertThat(sprechtage.loadByAccessToken(AccessToken.generate())).isEmpty();
  }

  @Test
  void unbekannteIdLiefertNichts() {
    assertThat(sprechtage.load(SprechtagId.generate())).isEmpty();
  }

  /**
   * Der erste INSERT hebt die Version auf 1. Das ist die Zusicherung, auf der die Migration V5
   * aufsetzt, wenn sie Bestandszeilen auf 1 statt auf 0 stellt.
   */
  @Test
  void dieVersionBeginntNachDemSpeichernBeiEins() {
    Sprechtag sprechtag = entwurf(klasse5a);
    assertThat(sprechtag.version()).isZero();

    sprechtage.save(sprechtag);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().version()).isEqualTo(1L);
  }

  /**
   * Ein Aggregat ist nach dem Speichern verbraucht: Es trägt noch die alte Version, die Datenbank
   * längst die neue. Ein zweites {@code speichere} derselben Instanz meldet deshalb einen Konflikt,
   * auch wenn niemand dazwischengekommen ist.
   *
   * <p>Bei einem frisch angelegten Sprechtag steht die Version der Instanz weiter auf 0 — Spring
   * Data JDBC hält sie darum für neu und setzt ein zweites INSERT auf dieselbe Id ab. Die Datenbank
   * meldet den Konflikt hier also als Schlüsseldublette und nicht als Versionskonflikt; Letzteren
   * zeigt {@link #zweiFensterAufDemselbenSprechtag_dasZweiteSchreibenScheitert()} am geladenen
   * Aggregat.
   */
  @Test
  void zweimalSpeichernDerselbenInstanzMeldetEinenKonflikt() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    assertThatThrownBy(() -> sprechtage.save(sprechtag))
        .as("verbrauchtes Aggregat, Version 0 — INSERT auf eine Id, die schon steht")
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void zweiFensterAufDemselbenSprechtag_dasZweiteSchreibenScheitert() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag fensterA = sprechtage.load(sprechtag.id()).orElseThrow();
    Sprechtag fensterB = sprechtage.load(sprechtag.id()).orElseThrow();

    fensterA.veroeffentlichen();
    sprechtage.save(fensterA);

    fensterB.changeDetails(
        "Anderer Titel",
        null,
        null,
        Schulkontakt.of("Sekretariat"));
    assertThatThrownBy(() -> sprechtage.save(fensterB))
        .isInstanceOf(OptimisticLockingFailureException.class);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  /** Issue #132: Entfernen nimmt die Teilnehmerliste mit — sie gehört zum Aggregat. */
  @Test
  void entferntDasGanzeAggregatSamtKlassen() {
    Sprechtag sprechtag = entwurf(klasse5a, klasse7b);
    sprechtage.save(sprechtag);

    sprechtage.delete(sprechtage.load(sprechtag.id()).orElseThrow());

    assertThat(sprechtage.load(sprechtag.id())).isEmpty();
    assertThat(jdbc.queryForObject("select count(*) from sprechtage_klassen", Long.class))
        .isZero();
  }

  /**
   * Entfernt wird gegen die geladene Version: Was ein anderes Fenster inzwischen veröffentlicht hat,
   * bleibt stehen. Mit {@code deleteById} statt {@code delete(entity)} fiele dieser Test durch.
   */
  @Test
  void zweiFensterAufDemselbenSprechtag_dasEntfernenNachDemVeroeffentlichenScheitert() {
    Sprechtag sprechtag = entwurf(klasse5a);
    sprechtage.save(sprechtag);

    Sprechtag fensterA = sprechtage.load(sprechtag.id()).orElseThrow();
    Sprechtag fensterB = sprechtage.load(sprechtag.id()).orElseThrow();

    fensterA.veroeffentlichen();
    sprechtage.save(fensterA);

    assertThatThrownBy(() -> sprechtage.delete(fensterB))
        .isInstanceOf(OptimisticLockingFailureException.class);

    assertThat(sprechtage.load(sprechtag.id()).orElseThrow().status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }
}
