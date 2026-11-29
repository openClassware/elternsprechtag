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

  private static final LocalDateTime BEGINN = LocalDateTime.of(2026, 7, 20, 14, 0);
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

  private Termin neuerTermin() {
    return Termin.create(sprechtag, lehrkraft, new TimeRange(BEGINN, BEGINN.plusMinutes(15)));
  }

  private Buchungsziel ziel() {
    return new Buchungsziel(lehrauftrag, lehrkraft, "Anna Berg", "BER", "5a", "Deutsch");
  }

  private Familie familie(String name) {
    return new Familie("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  @Test
  void speichereUndLade_gibtDasAggregatUnveraendertZurueck() {
    Termin termin = neuerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), ziel(), new Notiz("Anliegen"), BEGINN);
    termine.save(termin);

    Termin geladen = termine.load(termin.id()).orElseThrow();

    assertThat(geladen.id()).isEqualTo(termin.id());
    assertThat(geladen.sprechtag()).isEqualTo(sprechtag);
    assertThat(geladen.lehrkraft()).isEqualTo(lehrkraft);
    assertThat(geladen.timeRange()).isEqualTo(new TimeRange(BEGINN, BEGINN.plusMinutes(15)));
    assertThat(geladen.availability()).isEqualTo(Availability.VERFUEGBAR);
    assertThat(geladen.isBuchbar()).isFalse();
    Buchung geladeneBuchung = geladen.activeBuchung().orElseThrow();
    assertThat(geladeneBuchung.id()).isEqualTo(buchung);
    assertThat(geladeneBuchung.familie()).isEqualTo(familie("mueller"));
    assertThat(geladeneBuchung.buchungsziel()).isEqualTo(ziel());
    assertThat(geladeneBuchung.notiz()).contains(new Notiz("Anliegen"));
  }

  @Test
  void erinnerungVersendetAm_uebersteht_speichernUndLaden() {
    Termin termin = neuerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(termin);

    Termin geladen = termine.load(termin.id()).orElseThrow();
    assertThat(geladen.activeBuchung().orElseThrow().erinnerungSentAt()).isEmpty();

    geladen.remindBuchung(buchung, BEGINN.plusDays(2));
    termine.save(geladen);

    Termin erneutGeladen = termine.load(termin.id()).orElseThrow();
    assertThat(erneutGeladen.activeBuchung().orElseThrow().erinnerungSentAt())
        .contains(BEGINN.plusDays(2));
  }

  /** Issue #126: Das Pseudonym landet in der Zeile, die Notiz-Spalte wird leer. */
  @Test
  void anonymisierteBuchung_uebersteht_speichernUndLaden() {
    Termin termin = neuerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), ziel(), new Notiz("Anliegen"), BEGINN);
    termine.save(termin);

    Termin geladen = termine.load(termin.id()).orElseThrow();
    geladen.anonymisieren(Pseudonymization.withSeed("ab12", EMAIL), BEGINN.plusDays(31));
    termine.save(geladen);

    Buchung anonymisiert = termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow();
    assertThat(anonymisiert.id()).isEqualTo(buchung);
    assertThat(anonymisiert.familie())
        .isEqualTo(new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL));
    assertThat(anonymisiert.notiz()).isEmpty();
    // Issue #129: Der Vermerk an der Buchung übersteht den Weg durch die Datenbank.
    assertThat(anonymisiert.anonymisiertAm()).contains(BEGINN.plusDays(31));
    assertThat(
            jdbc.queryForObject(
                "select notiz from buchungen where id = ?", String.class, buchung.value()))
        .isNull();
  }

  @Test
  void buchungIds_bleibenUeberWiederholtesSpeichernStabil() {
    Termin termin = neuerTermin();
    BuchungId ersteId = termin.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(termin);

    // Dreimal erneut speichern — Spring Data JDBC schreibt die Kind-Zeilen dabei jedes Mal neu.
    for (int runde = 0; runde < 3; runde++) {
      termine.save(termine.load(termin.id()).orElseThrow());
    }

    assertThat(buchungIdsInDerDatenbank(termin)).containsExactly(ersteId.value());
    assertThat(termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id())
        .as("die Bestätigungsmail findet die Buchung nach dem Commit nur unter dieser Id")
        .isEqualTo(ersteId);
  }

  @Test
  void ladeZuBuchung_findetDasGanzeAggregat() {
    Termin termin = neuerTermin();
    BuchungId buchung = termin.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(termin);

    Termin geladen = termine.loadByBuchung(buchung).orElseThrow();

    assertThat(geladen.id()).isEqualTo(termin.id());
    // Ganz heißt: samt seiner Buchungen — ein Select nur auf `termin` brächte sie nicht mit.
    assertThat(geladen.activeBuchung().orElseThrow().id()).isEqualTo(buchung);
  }

  @Test
  void ladeZuBuchung_unbekannteBuchung_liefertNichts() {
    assertThat(termine.loadByBuchung(BuchungId.generate())).isEmpty();
  }

  @Test
  void stornoUndNeubuchung_lassenDieAlteBuchungsIdUnveraendert() {
    Termin termin = neuerTermin();
    BuchungId ersteId = termin.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(termin);

    Termin geladen = termine.load(termin.id()).orElseThrow();
    geladen.stornieren(ersteId);
    BuchungId zweiteId = geladen.buchen(familie("schmidt"), ziel(), null, BEGINN.plusMinutes(1));
    termine.save(geladen);

    Termin danach = termine.load(termin.id()).orElseThrow();
    assertThat(danach.buchungen())
        .extracting(Buchung::id, Buchung::status)
        .containsExactly(
            tuple(ersteId, BuchungStatus.STORNIERT),
            tuple(zweiteId, BuchungStatus.ZUGESAGT));
    assertThat(danach.activeBuchung().orElseThrow().id()).isEqualTo(zweiteId);
  }

  @Test
  void speichere_mitVeraltetemStand_meldetVersionskonflikt() {
    Termin termin = neuerTermin();
    termine.save(termin);

    Termin einer = termine.load(termin.id()).orElseThrow();
    Termin anderer = termine.load(termin.id()).orElseThrow();
    einer.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(einer);

    anderer.buchen(familie("schmidt"), ziel(), null, BEGINN);
    assertThatThrownBy(() -> termine.save(anderer))
        .as("genau dieser Konflikt wird im Use Case zu TerminBelegtException")
        .isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void verfuegbarkeit_wirdGespeichert() {
    Termin termin = neuerTermin();
    termin.markEntfallen();
    termine.save(termin);

    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.ENTFAELLT);
  }

  @Test
  void existierenFuer_kenntDenSprechtag() {
    assertThat(termine.existFor(sprechtag)).isFalse();

    termine.saveAll(List.of(neuerTermin(), neuerTermin()));

    assertThat(termine.existFor(sprechtag)).isTrue();
    assertThat(termine.existFor(SprechtagId.generate())).isFalse();
  }

  @Test
  void lade_unbekannterTermin_istLeer() {
    assertThat(termine.load(TerminId.generate()))
        .isEmpty();
  }

  private List<UUID> buchungIdsInDerDatenbank(Termin termin) {
    return jdbc.queryForList(
        "select id from buchungen where termin_id = ? order by erstellt_am",
        UUID.class,
        termin.id().value());
  }
}
