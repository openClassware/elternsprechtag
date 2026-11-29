package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.AusfallRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.AusfallSlotState;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.EntfallenRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.TagesplanRow;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchungsziel;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Notiz;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Die Leseseite des Ausfall-Dialogs (Sammelaktion „Lehrkraft fällt aus", Issue #156): drei
 * Zustände je Slot, korrekt abgeleitet aus {@code verfuegbarkeit} und einer optional daran
 * hängenden aktiven Buchung — auch bei mehreren Buchungen in der Historie desselben Slots.
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import({TerminePersistenceAdapter.class, TerminQueriesJdbcAdapter.class})
class TerminQueriesJdbcAdapterTest {

  private static final LocalDateTime START = LocalDateTime.of(2026, 7, 20, 14, 0);

  @Autowired private TerminePersistenceAdapter termine;
  @Autowired private TerminQueriesJdbcAdapter terminQueries;
  @Autowired private JdbcTemplate jdbc;

  private SprechtagId sprechtag;
  private LehrkraftId lehrkraft;
  private LehrauftragId lehrauftrag;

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

  private Termin newTermin(LocalDateTime start) {
    return Termin.create(sprechtag, lehrkraft, new TimeRange(start, start.plusMinutes(15)));
  }

  private Buchungsziel buchungsziel() {
    return new Buchungsziel(lehrauftrag, lehrkraft, "Anna Berg", "BER", "5a", "Deutsch");
  }

  private Familie familie(String name) {
    return new Familie("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  @Test
  void ausfallSlots_distinguishesBuchbarVergebenAndEntfallen() {
    Termin buchbar = newTermin(START);
    Termin vergeben = newTermin(START.plusMinutes(15));
    vergeben.buchen(familie("mueller"), buchungsziel(), null, START);
    Termin entfallen = newTermin(START.plusMinutes(30));
    entfallen.markEntfallen();
    termine.saveAll(List.of(buchbar, vergeben, entfallen));

    List<AusfallRow> rows = terminQueries.ausfallSlots(sprechtag, lehrkraft);

    assertThat(rows)
        .extracting(AusfallRow::time, AusfallRow::state)
        .containsExactly(
            tuple(LocalTime.of(14, 0), AusfallSlotState.BUCHBAR),
            tuple(LocalTime.of(14, 15), AusfallSlotState.VERGEBEN),
            tuple(LocalTime.of(14, 30), AusfallSlotState.ENTFALLEN));
    AusfallRow vergebeneRow = rows.get(1);
    assertThat(vergebeneRow.schuelerName()).isEqualTo("Kind mueller");
    assertThat(vergebeneRow.elternName()).isEqualTo("Eltern mueller");
    assertThat(vergebeneRow.empfaengerKey()).isNotNull();
    assertThat(rows.get(0).empfaengerKey()).isNull();
  }

  /** ADR 0007: Der Schlüssel unterscheidet Kinder an einer Adresse, nicht Termine eines Kindes. */
  @Test
  void ausfallSlots_empfaengerKey_appliesPerAddressAndSchueler() {
    Termin lena1 = newTermin(START);
    Termin lena2 = newTermin(START.plusMinutes(15));
    Termin ben = newTermin(START.plusMinutes(30));
    Familie lena = new Familie("Eltern Müller", "Lena Müller", "sekretariat@schule.example");
    lena1.buchen(lena, buchungsziel(), null, START);
    lena2.buchen(lena, buchungsziel(), null, START);
    ben.buchen(
        new Familie("Eltern Yilmaz", "Ben Yilmaz", "sekretariat@schule.example"),
        buchungsziel(),
        null,
        START);
    termine.saveAll(List.of(lena1, lena2, ben));

    List<AusfallRow> rows = terminQueries.ausfallSlots(sprechtag, lehrkraft);

    assertThat(rows.get(0).empfaengerKey())
        .isEqualTo(rows.get(1).empfaengerKey())
        .isNotEqualTo(rows.get(2).empfaengerKey());
  }

  @Test
  void ausfallSlots_severalBuchungenInTheHistory_showsOnlyTheActiveOne() {
    Termin termin = newTermin(START);
    var first = termin.buchen(familie("mueller"), buchungsziel(), null, START);
    termine.save(termin);
    Termin loaded = termine.load(termin.id()).orElseThrow();
    loaded.stornieren(first);
    loaded.buchen(familie("schmidt"), buchungsziel(), null, START.plusMinutes(1));
    termine.save(loaded);

    List<AusfallRow> rows = terminQueries.ausfallSlots(sprechtag, lehrkraft);

    assertThat(rows).singleElement().satisfies(row -> {
      assertThat(row.state()).isEqualTo(AusfallSlotState.VERGEBEN);
      assertThat(row.schuelerName()).isEqualTo("Kind schmidt");
    });
  }

  @Test
  void ausfallSlots_otherLehrkraft_staysExcluded() {
    termine.save(newTermin(START));

    assertThat(terminQueries.ausfallSlots(sprechtag, LehrkraftId.generate())).isEmpty();
  }

  /**
   * Issue #120: Der Tagesplan zeigt jeden angebotenen Slot mit seiner geltenden Buchung oder als
   * frei. Ein Slot, dessen Buchung storniert ist, gilt als frei; ein entfallener fehlt ganz.
   */
  @Test
  void tagesplan_showsVergebeneAndBuchbareSlots_withoutEntfalleneAndWithoutStornierte() {
    Termin vergeben = newTermin(START);
    vergeben.buchen(familie("mueller"), buchungsziel(), new Notiz("Bitte pünktlich"), START);
    Termin buchbar = newTermin(START.plusMinutes(15));
    Termin storniert = newTermin(START.plusMinutes(30));
    storniert.stornieren(storniert.buchen(familie("schmidt"), buchungsziel(), null, START));
    Termin entfallen = newTermin(START.plusMinutes(45));
    entfallen.markEntfallen();
    termine.saveAll(List.of(vergeben, buchbar, storniert, entfallen));

    List<TagesplanRow> rows = terminQueries.tagesplan(sprechtag);

    assertThat(rows)
        .extracting(TagesplanRow::startTime, TagesplanRow::vergeben, TagesplanRow::schuelerName)
        .containsExactly(
            tuple(LocalTime.of(14, 0), true, "Kind mueller"),
            tuple(LocalTime.of(14, 15), false, null),
            tuple(LocalTime.of(14, 30), false, null));
    TagesplanRow first = rows.getFirst();
    assertThat(first.lehrkraftId()).isEqualTo(lehrkraft.value());
    assertThat(first)
        .extracting(
            TagesplanRow::lehrkraftName,
            TagesplanRow::lehrkraftKuerzel,
            TagesplanRow::klasse,
            TagesplanRow::fach,
            TagesplanRow::elternName,
            TagesplanRow::notiz)
        .containsExactly("Anna Berg", "BER", "5a", "Deutsch", "Eltern mueller", "Bitte pünktlich");
  }

  /** Issue #126: Auch ein Slot, dessen einzige Buchung storniert ist, trägt Personenbezogenes. */
  @Test
  void withBuchungen_includesStornierteAndOmitsBuchbare() {
    Termin buchbar = newTermin(START);
    Termin vergeben = newTermin(START.plusMinutes(15));
    vergeben.buchen(familie("mueller"), buchungsziel(), null, START);
    Termin storniert = newTermin(START.plusMinutes(30));
    storniert.stornieren(storniert.buchen(familie("schmidt"), buchungsziel(), null, START));
    termine.saveAll(List.of(buchbar, vergeben, storniert));

    assertThat(terminQueries.withBuchungen(sprechtag))
        .containsExactlyInAnyOrder(vergeben.id(), storniert.id());
  }

  @Test
  void entfalleneByLehrkraft_noEntfallenerTermin_returnsEmptyList() {
    termine.saveAll(List.of(newTermin(START), newTermin(START.plusMinutes(15))));

    assertThat(terminQueries.entfalleneByLehrkraft(sprechtag)).isEmpty();
  }

  @Test
  void entfalleneByLehrkraft_countsOnlyEntfalleneByLehrkraft() {
    LehrkraftId secondLehrkraft = LehrkraftId.generate();
    jdbc.update(
        "insert into lehrer (id, vorname, nachname, kuerzel) values (?, ?, ?, ?)",
        secondLehrkraft.value(),
        "Carl",
        "Adler",
        "ADL");

    Termin buchbar = newTermin(START);
    Termin entfallenBerg1 = newTermin(START.plusMinutes(15));
    entfallenBerg1.markEntfallen();
    Termin entfallenBerg2 = newTermin(START.plusMinutes(30));
    entfallenBerg2.markEntfallen();
    Termin entfallenAdler =
        Termin.create(sprechtag, secondLehrkraft, new TimeRange(START, START.plusMinutes(15)));
    entfallenAdler.markEntfallen();
    termine.saveAll(List.of(buchbar, entfallenBerg1, entfallenBerg2, entfallenAdler));

    List<EntfallenRow> rows = terminQueries.entfalleneByLehrkraft(sprechtag);

    assertThat(rows)
        .extracting(EntfallenRow::lehrkraftId, EntfallenRow::count)
        .containsExactlyInAnyOrder(tuple(lehrkraft.value(), 2), tuple(secondLehrkraft.value(), 1));
  }
}
