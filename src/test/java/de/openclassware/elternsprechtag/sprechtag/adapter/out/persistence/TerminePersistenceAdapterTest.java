package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.sprechtag.domain.Availability;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchungsziel;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Notiz;
import de.openclassware.elternsprechtag.sprechtag.domain.Pseudonymization;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import de.openclassware.elternsprechtag.sprechtag.domain.TimeRange;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Der Beweis, den ADR 0004 ausdrücklich verlangt hat: trägt Spring Data JDBC ein Aggregat mit
 * Kind-Zeilen?
 *
 * <p>Spring Data JDBC schreibt die Kind-Zeilen beim Speichern neu (Delete-and-Insert). Weil die
 * Domäne ihre Ids selbst vergibt, <em>sollten</em> die {@code Buchung}-Ids dabei stabil bleiben —
 * daran hängt, dass {@code BuchungenConfirmed} sie nach dem Commit in den {@code @Async}-Listener
 * trägt und die Bestätigungsmail sie noch findet. Das war anzunehmen und ist hier bewiesen.
 *
 * <p>Ebenso geprüft: das optimistische Sperren am Root, auf dem der Buchungsvorgang aufsetzt
 * (ADR 0005).
 */
@DataJdbcTest
// Gegen die konfigurierte Postgres testen statt gegen eine untergeschobene Datenbank — die
// Aggregat-Zuordnung und das Locking sollen gegen dasselbe Schema laufen wie im Betrieb.
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import(TerminePersistenceAdapter.class)
class TerminePersistenceAdapterTest {

  private static final LocalDateTime START = LocalDateTime.of(2026, 7, 20, 14, 0);
  private static final String EMAIL = "anonym@schule.example";

  @Autowired private TerminePersistenceAdapter termine;
  @Autowired private JdbcTemplate jdbc;

  private SprechtagId sprechtag;
  private LehrkraftId lehrkraft;
  private LehrauftragId lehrauftrag;

  /**
   * Fremdschlüssel-Kulisse per SQL statt über die Fixtures der Use-Case-Naht: Dieser Test kennt
   * bewusst nur den Persistenz-Adapter, nicht die halbe Anwendung.
   */
  @BeforeEach
  void stammdaten() {
    sprechtag = SprechtagId.generate();
    lehrkraft = LehrkraftId.generate();
    lehrauftrag = LehrauftragId.generate();
    UUID klasse = UUID.randomUUID();
    UUID fach = UUID.randomUUID();

    jdbc.update(
        "insert into sprechtage (id, titel, start_date, start_time, end_time, slot_in_minutes,"
            + " access_token, status, schulkontakt) values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        sprechtag.value(),
        "Frühling",
        LocalDate.of(2026, 7, 20),
        LocalTime.of(14, 0),
        LocalTime.of(15, 0),
        15,
        UUID.randomUUID().toString(),
        "VEROEFFENTLICHT",
        "Sekretariat");
    jdbc.update(
        "insert into lehrer (id, vorname, nachname, kuerzel) values (?, ?, ?, ?)",
        lehrkraft.value(),
        "Anna",
        "Berg",
        "BER");
    jdbc.update("insert into klassen (id, name) values (?, ?)", klasse, "5a");
    jdbc.update(
        "insert into faecher (id, name, short_name) values (?, ?, ?)", fach, "Deutsch", "D");
    jdbc.update(
        "insert into lehrauftrag (id, lehrer_id, klasse_id, fach_id) values (?, ?, ?, ?)",
        lehrauftrag.value(),
        lehrkraft.value(),
        klasse,
        fach);
  }

  private Termin newTermin() {
    return Termin.create(sprechtag, lehrkraft, new TimeRange(START, START.plusMinutes(15)));
  }

  private Buchungsziel buchungsziel() {
    return new Buchungsziel(lehrauftrag, lehrkraft, "Anna Berg", "BER", "5a", "Deutsch");
  }

  private Familie familie(String name) {
    return new Familie("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  @Test
  void saveAndLoad_returnsTheAggregateUnchanged() {
    Termin termin = newTermin();
    BuchungId buchung =
        termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), START);
    termine.save(termin);

    Termin loaded = termine.load(termin.id()).orElseThrow();

    assertThat(loaded.id()).isEqualTo(termin.id());
    assertThat(loaded.sprechtag()).isEqualTo(sprechtag);
    assertThat(loaded.lehrkraft()).isEqualTo(lehrkraft);
    assertThat(loaded.timeRange()).isEqualTo(new TimeRange(START, START.plusMinutes(15)));
    assertThat(loaded.availability()).isEqualTo(Availability.VERFUEGBAR);
    assertThat(loaded.isBuchbar()).isFalse();
    Buchung loadedBuchung = loaded.activeBuchung().orElseThrow();
    assertThat(loadedBuchung.id()).isEqualTo(buchung);
    assertThat(loadedBuchung.familie()).isEqualTo(familie("mueller"));
    assertThat(loadedBuchung.buchungsziel()).isEqualTo(buchungsziel());
    assertThat(loadedBuchung.notiz()).contains(new Notiz("Anliegen"));
  }

  @Test
  void erinnerungSentAt_survivesSavingAndLoading() {
    Termin termin = newTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(termin);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    assertThat(loaded.activeBuchung().orElseThrow().erinnerungSentAt()).isEmpty();

    loaded.remindBuchung(buchung, START.plusDays(2));
    termine.save(loaded);

    Termin reloaded = termine.load(termin.id()).orElseThrow();
    assertThat(reloaded.activeBuchung().orElseThrow().erinnerungSentAt())
        .contains(START.plusDays(2));
  }

  /** Issue #126: Das Pseudonym landet in der Zeile, die Notiz-Spalte wird leer. */
  @Test
  void anonymisierteBuchung_survivesSavingAndLoading() {
    Termin termin = newTermin();
    BuchungId buchung =
        termin.buchen(familie("mueller"), buchungsziel(), new Notiz("Anliegen"), START);
    termine.save(termin);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.anonymisieren(Pseudonymization.withSeed("ab12", EMAIL), START.plusDays(31));
    termine.save(loaded);

    Buchung anonymisiert = termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow();
    assertThat(anonymisiert.id()).isEqualTo(buchung);
    assertThat(anonymisiert.familie())
        .isEqualTo(new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL));
    assertThat(anonymisiert.notiz()).isEmpty();
    // Issue #129: Der Vermerk an der Buchung übersteht den Weg durch die Datenbank.
    assertThat(anonymisiert.anonymisiertAm()).contains(START.plusDays(31));
    assertThat(
            jdbc.queryForObject(
                "select notiz from buchungen where id = ?", String.class, buchung.value()))
        .isNull();
  }

  @Test
  void buchungIds_stayStableAcrossRepeatedSaving() {
    Termin termin = newTermin();
    BuchungId firstId = termin.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(termin);

    // Dreimal erneut speichern — Spring Data JDBC schreibt die Kind-Zeilen dabei jedes Mal neu.
    for (int round = 0; round < 3; round++) {
      termine.save(termine.load(termin.id()).orElseThrow());
    }

    assertThat(buchungIdsInDatabase(termin)).containsExactly(firstId.value());
    assertThat(termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id())
        .as("die Bestätigungsmail findet die Buchung nach dem Commit nur unter dieser Id")
        .isEqualTo(firstId);
  }

  @Test
  void loadByBuchung_findsTheWholeAggregate() {
    Termin termin = newTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(termin);

    Termin loaded = termine.loadByBuchung(buchung).orElseThrow();

    assertThat(loaded.id()).isEqualTo(termin.id());
    // Ganz heißt: samt seiner Buchungen — ein Select nur auf `termin` brächte sie nicht mit.
    assertThat(loaded.activeBuchung().orElseThrow().id()).isEqualTo(buchung);
  }

  @Test
  void loadByBuchung_unknownBuchung_returnsNothing() {
    assertThat(termine.loadByBuchung(BuchungId.generate())).isEmpty();
  }

  @Test
  void stornoAndNewBuchung_leaveTheOldBuchungIdUnchanged() {
    Termin termin = newTermin();
    BuchungId firstId = termin.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(termin);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.stornieren(firstId);
    BuchungId secondId =
        loaded.buchen(familie("schmidt"), buchungsziel(), null, START.plusMinutes(1));
    termine.save(loaded);

    Termin afterwards = termine.load(termin.id()).orElseThrow();
    assertThat(afterwards.buchungen())
        .extracting(Buchung::id, Buchung::status)
        .containsExactly(
            tuple(firstId, BuchungStatus.STORNIERT),
            tuple(secondId, BuchungStatus.ZUGESAGT));
    assertThat(afterwards.activeBuchung().orElseThrow().id()).isEqualTo(secondId);
  }

  @Test
  void save_withOutdatedState_reportsVersionConflict() {
    Termin termin = newTermin();
    termine.save(termin);

    Termin one = termine.load(termin.id()).orElseThrow();
    Termin other = termine.load(termin.id()).orElseThrow();
    one.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(one);

    other.buchen(familie("schmidt"), buchungsziel(), null, START);
    assertThatThrownBy(() -> termine.save(other))
        .as("genau dieser Konflikt wird im Use Case zu TerminBelegtException")
        .isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void availability_isSaved() {
    Termin termin = newTermin();
    termin.markEntfallen();
    termine.save(termin);

    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.ENTFAELLT);
  }

  @Test
  void existFor_knowsTheSprechtag() {
    assertThat(termine.existFor(sprechtag)).isFalse();

    termine.saveAll(List.of(newTermin(), newTermin()));

    assertThat(termine.existFor(sprechtag)).isTrue();
    assertThat(termine.existFor(SprechtagId.generate())).isFalse();
  }

  @Test
  void load_unknownTermin_isEmpty() {
    assertThat(termine.load(TerminId.generate()))
        .isEmpty();
  }

  private List<UUID> buchungIdsInDatabase(Termin termin) {
    return jdbc.queryForList(
        "select id from buchungen where termin_id = ? order by erstellt_am",
        UUID.class,
        termin.id().value());
  }
}
