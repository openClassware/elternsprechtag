package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.NotReachedRow;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchungsziel;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.Pseudonymization;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TimeRange;
import de.openclassware.elternsprechtag.sprechtag.domain.Zustellung;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Write and read side of the Zustellungen (Issue #110) against the real schema: the upsert per
 * Buchung and type, the rule "not reached" and — the reason why the table has no foreign key — that
 * a Zustellung survives the rewriting of the Buchungen when a Termin is saved.
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
  ZustellungenJdbcAdapter.class,
  BuchungQueriesJdbcAdapter.class,
  TerminePersistenceAdapter.class
})
class ZustellungenJdbcAdapterTest {

  private static final LocalDateTime START = LocalDateTime.of(2026, 7, 20, 14, 0);
  private static final LocalDateTime DISPATCHED_AT = LocalDateTime.of(2026, 7, 1, 9, 30);

  @Autowired private ZustellungenJdbcAdapter zustellungen;
  @Autowired private BuchungQueriesJdbcAdapter buchungQueries;
  @Autowired private TerminePersistenceAdapter termine;
  @Autowired private JdbcTemplate jdbc;

  private SprechtagId sprechtag;
  private LehrkraftId lehrkraft;
  private LehrauftragId lehrauftrag;
  private int slot;

  /** Foreign key backdrop by SQL, as in {@code TerminePersistenceAdapterTest}. */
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
        LocalTime.of(16, 0),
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

  /** A new Termin in the next unused Slot, gebucht by this Familie. */
  private Termin gebuchterTermin(String name) {
    return gebuchterTermin("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  /**
   * Like {@link #gebuchterTermin(String)}, with an arbitrary address — for siblings at one address.
   */
  private Termin gebuchterTermin(String eltern, String schueler, String email) {
    LocalDateTime start = START.plusMinutes(15L * slot++);
    Termin termin =
        Termin.create(sprechtag, lehrkraft, new TimeRange(start, start.plusMinutes(15)));
    termin.buchen(
        new Familie(eltern, schueler, email),
        new Buchungsziel(lehrauftrag, lehrkraft, "Anna Berg", "BER", "5a", "Deutsch"),
        null,
        start);
    termine.save(termin);
    return termin;
  }

  private static BuchungId buchungOf(Termin termin) {
    return termin.activeBuchung().orElseThrow().id();
  }

  private void record(BuchungId buchung, MailType type, ZustellungResult result) {
    zustellungen.save(List.of(Zustellung.record(buchung, type, result, DISPATCHED_AT)));
  }

  @Test
  void fehlgeschlageneZustellung_atActiveBuchung_isNotReached() {
    BuchungId buchung = buchungOf(gebuchterTermin("mueller"));

    record(buchung, MailType.BESTAETIGUNG, ZustellungResult.FEHLGESCHLAGEN);

    assertThat(buchungQueries.notReached(sprechtag))
        .containsExactly(
            new NotReachedRow(
                MailType.BESTAETIGUNG,
                DISPATCHED_AT,
                "mueller@example.com",
                "Kind mueller",
                "5a",
                List.of("Eltern mueller")));
  }

  @Test
  void abgeschickteZustellung_isNotNotReached() {
    BuchungId buchung = buchungOf(gebuchterTermin("mueller"));

    record(buchung, MailType.BESTAETIGUNG, ZustellungResult.ABGESCHICKT);

    assertThat(buchungQueries.notReached(sprechtag)).isEmpty();
    assertThat(buchungQueries.notReachedBySprechtag()).doesNotContainKey(sprechtag.value());
  }

  @Test
  void newMessageOfTheSameType_replacesThePreviousOne() {
    BuchungId buchung = buchungOf(gebuchterTermin("mueller"));
    record(buchung, MailType.ERINNERUNG, ZustellungResult.FEHLGESCHLAGEN);

    record(buchung, MailType.ERINNERUNG, ZustellungResult.ABGESCHICKT);

    assertThat(buchungQueries.notReached(sprechtag)).isEmpty();
    assertThat(jdbc.queryForObject("select count(*) from zustellungen", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void differentTypes_existSideBySide() {
    BuchungId buchung = buchungOf(gebuchterTermin("mueller"));

    record(buchung, MailType.BESTAETIGUNG, ZustellungResult.FEHLGESCHLAGEN);
    record(buchung, MailType.ERINNERUNG, ZustellungResult.ABGESCHICKT);

    assertThat(buchungQueries.notReached(sprechtag))
        .extracting(NotReachedRow::type)
        .containsExactly(MailType.BESTAETIGUNG);
  }

  /** The reason for "no foreign key" in V12: Spring Data JDBC rewrites Buchungen. */
  @Test
  void zustellung_survivesTheRewritingOfTheBuchungen() {
    Termin termin = gebuchterTermin("mueller");
    BuchungId buchung = buchungOf(termin);
    record(buchung, MailType.BESTAETIGUNG, ZustellungResult.FEHLGESCHLAGEN);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.remindBuchung(buchung, DISPATCHED_AT.plusDays(1));
    termine.save(loaded);

    assertThat(buchungQueries.notReached(sprechtag)).hasSize(1);
  }

  @Test
  void storno_takesTheFehlgeschlageneBuchungsbestaetigung_offTheList() {
    Termin termin = gebuchterTermin("mueller");
    BuchungId buchung = buchungOf(termin);
    record(buchung, MailType.BESTAETIGUNG, ZustellungResult.FEHLGESCHLAGEN);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.stornieren(buchung);
    termine.save(loaded);

    assertThat(buchungQueries.notReached(sprechtag)).isEmpty();
  }

  @Test
  void ausfallMessage_staysAtTheEntfallenBuchung() {
    Termin termin = gebuchterTermin("mueller");
    BuchungId buchung = buchungOf(termin);
    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.markEntfallen();
    termine.save(loaded);

    record(buchung, MailType.AUSFALL, ZustellungResult.FEHLGESCHLAGEN);

    assertThat(buchungQueries.notReached(sprechtag))
        .extracting(NotReachedRow::type, NotReachedRow::elternEmail)
        .containsExactly(tuple(MailType.AUSFALL, "mueller@example.com"));
  }

  @Test
  void anonymisierteBuchung_isNoLongerNotReached() {
    Termin termin = gebuchterTermin("mueller");
    BuchungId buchung = buchungOf(termin);
    record(buchung, MailType.ABSAGE, ZustellungResult.FEHLGESCHLAGEN);

    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.anonymisieren(Pseudonymization.withSeed("ab12", "anonym@schule.example"), DISPATCHED_AT);
    termine.save(loaded);

    assertThat(buchungQueries.notReached(sprechtag)).isEmpty();
  }

  private void recordAbsage(Termin... termine) {
    List<Zustellung> recorded = new ArrayList<>();
    for (Termin termin : termine) {
      recorded.add(
          Zustellung.record(
              buchungOf(termin), MailType.ABSAGE, ZustellungResult.FEHLGESCHLAGEN, DISPATCHED_AT));
    }
    zustellungen.save(recorded);
  }

  @Test
  void twoBuchungenOfOneSchueler_areOneMessage() {
    // The same Schüler with two Lehrkräfte: one message that carried both Buchungen.
    Termin first = gebuchterTermin("mueller");
    Termin second = gebuchterTermin("mueller");
    Termin third = gebuchterTermin("schmidt");
    recordAbsage(first, second, third);

    assertThat(buchungQueries.notReachedBySprechtag()).containsEntry(sprechtag.value(), 2);
    assertThat(buchungQueries.notReached(sprechtag))
        .extracting(NotReachedRow::schuelerName)
        .containsExactly("Kind mueller", "Kind schmidt");
  }

  /**
   * ADR 0007: siblings and Familien at the Stellvertreteradresse are one message each at one
   * address.
   */
  @Test
  void twoSchuelerAtOneAddress_areTwoMessages() {
    Termin lena = gebuchterTermin("Eltern Müller", "Lena Müller", "sekretariat@schule.example");
    Termin ben = gebuchterTermin("Eltern Yilmaz", "Ben Yilmaz", "sekretariat@schule.example");
    recordAbsage(lena, ben);

    assertThat(buchungQueries.notReachedBySprechtag()).containsEntry(sprechtag.value(), 2);
    assertThat(buchungQueries.notReached(sprechtag))
        .extracting(NotReachedRow::schuelerName, NotReachedRow::elternNames)
        .containsExactly(
            tuple("Ben Yilmaz", List.of("Eltern Yilmaz")),
            tuple("Lena Müller", List.of("Eltern Müller")));
  }

  @Test
  void differingElternNamesOfTheSameSchueler_bothStayVisible() {
    Termin first = gebuchterTermin("Petra Müller", "Lena Müller", "mueller@example.com");
    Termin second = gebuchterTermin("P. Müller", "Lena Müller", "mueller@example.com");
    recordAbsage(first, second);

    assertThat(buchungQueries.notReached(sprechtag))
        .singleElement()
        .satisfies(
            row ->
                assertThat(row.elternNames())
                    .containsExactlyInAnyOrder("P. Müller", "Petra Müller"));
  }
}
