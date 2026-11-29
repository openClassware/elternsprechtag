package de.openclassware.elternsprechtag;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * V11 adds the timestamp of the Anonymisierung to existing Buchungen (Issue #129): what the run
 * from #126 has already anonymisiert would otherwise still be offered "Angaben entfernen" in the
 * Auswertung.
 *
 * <p>Like {@link DatabaseAfterRollbackTest}, the test creates the state itself: it migrates an
 * empty test database only up to V10, creates existing data there and then has the regular Flyway
 * of this context apply the rest.
 */
@SpringBootTest
@ActiveProfiles("test")
class BuchungAnonymisiertAmMigrationTest {

  private static final UUID ANONYMISIERTE_BUCHUNG = UUID.randomUUID();
  private static final UUID OPEN_BUCHUNG = UUID.randomUUID();
  private static final LocalDateTime RUN = LocalDateTime.of(2026, 9, 1, 1, 0);

  @Autowired private DataSource dataSource;

  /** The regular Flyway of this context: search paths and validation rules of the application. */
  @Autowired private Flyway flyway;

  @Test
  void v11_takesOverTheTimestampOfTheSprechtagOnlyForItsBuchungen() {
    migrateToV10WithExistingData();

    flyway.migrate();

    JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    assertThat(anonymisiertAm(jdbc, ANONYMISIERTE_BUCHUNG)).isEqualTo(RUN);
    assertThat(anonymisiertAm(jdbc, OPEN_BUCHUNG)).isNull();
  }

  /** Leaves behind an empty database at the current state — otherwise it outlives the test run. */
  @AfterEach
  void cleanUp() {
    freshFlyway().load().clean();
    flyway.migrate();
  }

  private void migrateToV10WithExistingData() {
    Flyway upToV10 = freshFlyway().target("10").load();
    upToV10.clean();
    upToV10.migrate();

    JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    UUID fach = UUID.randomUUID();
    UUID klasse = UUID.randomUUID();
    UUID lehrkraft = UUID.randomUUID();
    UUID lehrauftrag = UUID.randomUUID();
    jdbc.update("insert into faecher (id, name, short_name) values (?, 'Deutsch', 'D')", fach);
    jdbc.update("insert into klassen (id, name) values (?, '5a')", klasse);
    jdbc.update(
        "insert into lehrer (id, vorname, nachname, kuerzel) values (?, 'Anna', 'Berg', 'BER')",
        lehrkraft);
    jdbc.update(
        "insert into lehrauftrag (id, lehrer_id, klasse_id, fach_id) values (?, ?, ?, ?)",
        lehrauftrag,
        lehrkraft,
        klasse,
        fach);

    insertBuchung(
        jdbc, sprechtag(jdbc, "herbst", RUN), lehrkraft, lehrauftrag, ANONYMISIERTE_BUCHUNG);
    insertBuchung(jdbc, sprechtag(jdbc, "fruehling", null), lehrkraft, lehrauftrag, OPEN_BUCHUNG);
  }

  private static UUID sprechtag(JdbcTemplate jdbc, String token, LocalDateTime anonymisiertAm) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        insert into sprechtage (id, titel, start_date, start_time, end_time, slot_in_minutes,
                                access_token, status, schulkontakt, erinnerung_vorlauf,
                                anmeldefrist_tage, anonymisiert_am)
        values (?, ?, date '2026-07-20', time '14:00', time '15:00', 15, ?, 'ABGESCHLOSSEN',
                'Sekretariat', 'KEINE', 7, ?)
        """,
        id,
        "Sprechtag " + token,
        token,
        anonymisiertAm);
    return id;
  }

  private static void insertBuchung(
      JdbcTemplate jdbc, UUID sprechtag, UUID lehrkraft, UUID lehrauftrag, UUID buchung) {
    UUID termin = UUID.randomUUID();
    jdbc.update(
        """
        insert into termin (id, startzeit, endzeit, verfuegbarkeit, version, lehrer_id, sprechtag_id)
        values (?, timestamp '2026-07-20 14:00', timestamp '2026-07-20 14:15', 'VERFUEGBAR', 1, ?, ?)
        """,
        termin,
        lehrkraft,
        sprechtag);
    jdbc.update(
        """
        insert into buchungen (id, erstellt_am, status, schueler_name, eltern_name, eltern_email,
                               lehrauftrag_id, termin_id, lehrkraft_id, lehrkraft_name,
                               lehrkraft_kuerzel, klasse_name, fach_name)
        values (?, timestamp '2026-07-01 10:00', 'ZUGESAGT', 'Kind', 'Eltern', 'e@example.org',
                ?, ?, ?, 'Anna Berg', 'BER', '5a', 'Deutsch')
        """,
        buchung,
        lehrauftrag,
        termin,
        lehrkraft);
  }

  private static LocalDateTime anonymisiertAm(JdbcTemplate jdbc, UUID buchung) {
    return jdbc.queryForObject(
        "select anonymisiert_am from buchungen where id = ?", LocalDateTime.class, buchung);
  }

  private FluentConfiguration freshFlyway() {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .cleanDisabled(false);
  }
}
