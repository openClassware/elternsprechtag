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
@Import({TerminePersistenceAdapter.class, TerminAnsichtenJdbcAdapter.class})
class TerminAnsichtenJdbcAdapterTest {

  private static final LocalDateTime BEGINN = LocalDateTime.of(2026, 7, 20, 14, 0);

  @Autowired private TerminePersistenceAdapter termine;
  @Autowired private TerminAnsichtenJdbcAdapter ausfallSlots;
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

  private Termin neuerTermin(LocalDateTime beginn) {
    return Termin.create(sprechtag, lehrkraft, new TimeRange(beginn, beginn.plusMinutes(15)));
  }

  private Buchungsziel ziel() {
    return new Buchungsziel(lehrauftrag, lehrkraft, "Anna Berg", "BER", "5a", "Deutsch");
  }

  private Familie familie(String name) {
    return new Familie("Eltern " + name, "Kind " + name, name + "@example.com");
  }

  @Test
  void ausfallSlots_unterscheidetFreiGebuchtUndEntfallen() {
    Termin frei = neuerTermin(BEGINN);
    Termin gebucht = neuerTermin(BEGINN.plusMinutes(15));
    gebucht.buchen(familie("mueller"), ziel(), null, BEGINN);
    Termin entfallen = neuerTermin(BEGINN.plusMinutes(30));
    entfallen.markEntfallen();
    termine.saveAll(List.of(frei, gebucht, entfallen));

    List<AusfallRow> zeilen = ausfallSlots.ausfallSlots(sprechtag, lehrkraft);

    assertThat(zeilen)
        .extracting(AusfallRow::time, AusfallRow::state)
        .containsExactly(
            tuple(LocalTime.of(14, 0), AusfallSlotState.BUCHBAR),
            tuple(LocalTime.of(14, 15), AusfallSlotState.VERGEBEN),
            tuple(LocalTime.of(14, 30), AusfallSlotState.ENTFALLEN));
    AusfallRow gebuchteZeile = zeilen.get(1);
    assertThat(gebuchteZeile.schuelerName()).isEqualTo("Kind mueller");
    assertThat(gebuchteZeile.elternName()).isEqualTo("Eltern mueller");
    assertThat(gebuchteZeile.empfaengerKey()).isNotNull();
    assertThat(zeilen.get(0).empfaengerKey()).isNull();
  }

  /** ADR 0007: Der Schlüssel unterscheidet Kinder an einer Adresse, nicht Termine eines Kindes. */
  @Test
  void ausfallSlots_empfaengerSchluessel_giltJeAdresseUndKind() {
    Termin lena1 = neuerTermin(BEGINN);
    Termin lena2 = neuerTermin(BEGINN.plusMinutes(15));
    Termin ben = neuerTermin(BEGINN.plusMinutes(30));
    Familie lena = new Familie("Eltern Müller", "Lena Müller", "sekretariat@schule.example");
    lena1.buchen(lena, ziel(), null, BEGINN);
    lena2.buchen(lena, ziel(), null, BEGINN);
    ben.buchen(
        new Familie("Eltern Yilmaz", "Ben Yilmaz", "sekretariat@schule.example"),
        ziel(),
        null,
        BEGINN);
    termine.saveAll(List.of(lena1, lena2, ben));

    List<AusfallRow> zeilen = ausfallSlots.ausfallSlots(sprechtag, lehrkraft);

    assertThat(zeilen.get(0).empfaengerKey())
        .isEqualTo(zeilen.get(1).empfaengerKey())
        .isNotEqualTo(zeilen.get(2).empfaengerKey());
  }

  @Test
  void ausfallSlots_mehrereBuchungenInDerHistorie_zeigtNurDieAktive() {
    Termin termin = neuerTermin(BEGINN);
    var erste = termin.buchen(familie("mueller"), ziel(), null, BEGINN);
    termine.save(termin);
    Termin geladen = termine.load(termin.id()).orElseThrow();
    geladen.stornieren(erste);
    geladen.buchen(familie("schmidt"), ziel(), null, BEGINN.plusMinutes(1));
    termine.save(geladen);

    List<AusfallRow> zeilen = ausfallSlots.ausfallSlots(sprechtag, lehrkraft);

    assertThat(zeilen).singleElement().satisfies(zeile -> {
      assertThat(zeile.state()).isEqualTo(AusfallSlotState.VERGEBEN);
      assertThat(zeile.schuelerName()).isEqualTo("Kind schmidt");
    });
  }

  @Test
  void ausfallSlots_andereLehrkraft_bleibtAusgeschlossen() {
    termine.save(neuerTermin(BEGINN));

    assertThat(ausfallSlots.ausfallSlots(sprechtag, LehrkraftId.generate())).isEmpty();
  }

  /**
   * Issue #120: Der Tagesplan zeigt jeden angebotenen Slot mit seiner geltenden Buchung oder als
   * frei. Ein Slot, dessen Buchung storniert ist, gilt als frei; ein entfallener fehlt ganz.
   */
  @Test
  void tagesplan_zeigtGebuchteUndFreieSlots_ohneEntfalleneUndOhneStornierte() {
    Termin gebucht = neuerTermin(BEGINN);
    gebucht.buchen(familie("mueller"), ziel(), new Notiz("Bitte pünktlich"), BEGINN);
    Termin frei = neuerTermin(BEGINN.plusMinutes(15));
    Termin storniert = neuerTermin(BEGINN.plusMinutes(30));
    storniert.stornieren(storniert.buchen(familie("schmidt"), ziel(), null, BEGINN));
    Termin entfallen = neuerTermin(BEGINN.plusMinutes(45));
    entfallen.markEntfallen();
    termine.saveAll(List.of(gebucht, frei, storniert, entfallen));

    List<TagesplanRow> zeilen = ausfallSlots.tagesplan(sprechtag);

    assertThat(zeilen)
        .extracting(TagesplanRow::startTime, TagesplanRow::vergeben, TagesplanRow::schuelerName)
        .containsExactly(
            tuple(LocalTime.of(14, 0), true, "Kind mueller"),
            tuple(LocalTime.of(14, 15), false, null),
            tuple(LocalTime.of(14, 30), false, null));
    TagesplanRow erste = zeilen.getFirst();
    assertThat(erste.lehrkraftId()).isEqualTo(lehrkraft.value());
    assertThat(erste)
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
  void mitBuchungen_zaehltStornierteMitUndLaesstFreieAus() {
    Termin frei = neuerTermin(BEGINN);
    Termin gebucht = neuerTermin(BEGINN.plusMinutes(15));
    gebucht.buchen(familie("mueller"), ziel(), null, BEGINN);
    Termin storniert = neuerTermin(BEGINN.plusMinutes(30));
    storniert.stornieren(storniert.buchen(familie("schmidt"), ziel(), null, BEGINN));
    termine.saveAll(List.of(frei, gebucht, storniert));

    assertThat(ausfallSlots.withBuchungen(sprechtag))
        .containsExactlyInAnyOrder(gebucht.id(), storniert.id());
  }

  @Test
  void entfalleneJeLehrkraft_keinTerminEntfaellt_liefertLeereListe() {
    termine.saveAll(List.of(neuerTermin(BEGINN), neuerTermin(BEGINN.plusMinutes(15))));

    assertThat(ausfallSlots.entfalleneByLehrkraft(sprechtag)).isEmpty();
  }

  @Test
  void entfalleneJeLehrkraft_zaehltNurEntfalleneJeLehrkraft() {
    LehrkraftId zweiteLehrkraft = LehrkraftId.generate();
    jdbc.update(
        "insert into lehrer (id, vorname, nachname, kuerzel) values (?, ?, ?, ?)",
        zweiteLehrkraft.value(),
        "Carl",
        "Adler",
        "ADL");

    Termin frei = neuerTermin(BEGINN);
    Termin entfallenBerg1 = neuerTermin(BEGINN.plusMinutes(15));
    entfallenBerg1.markEntfallen();
    Termin entfallenBerg2 = neuerTermin(BEGINN.plusMinutes(30));
    entfallenBerg2.markEntfallen();
    Termin entfallenAdler =
        Termin.create(sprechtag, zweiteLehrkraft, new TimeRange(BEGINN, BEGINN.plusMinutes(15)));
    entfallenAdler.markEntfallen();
    termine.saveAll(List.of(frei, entfallenBerg1, entfallenBerg2, entfallenAdler));

    List<EntfallenRow> zeilen = ausfallSlots.entfalleneByLehrkraft(sprechtag);

    assertThat(zeilen)
        .extracting(EntfallenRow::lehrkraftId, EntfallenRow::count)
        .containsExactlyInAnyOrder(tuple(lehrkraft.value(), 2), tuple(zweiteLehrkraft.value(), 1));
  }
}
