package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Anonymisieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * The daily Anonymisierung run (Issue #126) against a real database, with the default
 * Aufbewahrungsfrist of 30 days: candidates come from the query ports, the binding check and change
 * happen at every aggregate. The edge cases of the Aufbewahrungsfrist stand without Spring in
 * {@code SprechtagTest}, those of the replacement values in {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
// An address away from the default: that proves that it comes from the configuration.
@TestPropertySource(properties = "elternsprechtag.anonymisierung-email=" + AnonymisierenTest.EMAIL)
class AnonymisierenTest extends AbstractServiceTest {

  static final String EMAIL = "anonym@schule.example";

  @Autowired private Anonymisieren anonymisieren;

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  /** A veröffentlichter Sprechtag on the desired date with its Slots created. */
  private Fixture veroeffentlichterSprechtag(LocalDate date) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            date,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  /**
   * Through the Nachtragen by the Organizer: it stays open until the Abschluss, also after the
   * date.
   */
  private void buchen(UUID lehrauftrag, Termin termin, String name) {
    nachtragen.nachtragen(
        new NachtragenRequest(
            "Eltern " + name,
            "Kind " + name,
            name + "@example.com",
            List.of(new NachtragenWunsch(lehrauftrag, termin.id().value(), "Anliegen " + name))));
  }

  @Test
  void anonymisieren_afterExpiry_replacesAllBuchungenAndRecordsTheSprechtag() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    buchen(f.lehrauftrag(), allTermine().get(1), "schmidt");
    stornieren(buchung -> buchung.familie().elternName().equals("Eltern schmidt"));
    abschliessen(f.sprechtag().id().value());

    int count = anonymisieren.anonymisieren();

    assertThat(count).isEqualTo(1);
    List<Buchung> buchungen = allBuchungen();
    assertThat(buchungen).hasSize(2);
    assertThat(buchungen)
        .allSatisfy(
            buchung -> {
              assertThat(buchung.familie().elternName()).matches("Eltern-[0-9a-f]{8}-00[12]");
              assertThat(buchung.familie().schuelerName()).matches("Schueler-[0-9a-f]{8}-00[12]");
              assertThat(buchung.familie().email()).isEqualTo(EMAIL);
              assertThat(buchung.notiz()).isEmpty();
            });
    assertThat(buchungen)
        .extracting(Buchung::status)
        .containsExactly(BuchungStatus.ZUGESAGT, BuchungStatus.STORNIERT);
    Sprechtag afterwards = loadSprechtag(f.sprechtag().id().value());
    assertThat(afterwards.anonymisiertAm()).isPresent();
    // Issue #129: the run marks every Buchung as well — the Auswertung no longer offers "Angaben
    // entfernen" there.
    assertThat(buchungen).allSatisfy(buchung -> assertThat(buchung.anonymisiertAm()).isPresent());
    assertThat(afterwards.status()).isEqualTo(SprechtagStatus.ABGESCHLOSSEN);
  }

  /**
   * The Aufbewahrungsfrist also applies to the abgesagter Sprechtag — its Buchungen are just as
   * personal.
   */
  @Test
  void anonymisieren_abgesagterSprechtagToo() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    absagen.absagen(f.sprechtag().id().value());

    int count = anonymisieren.anonymisieren();

    assertThat(count).isEqualTo(1);
    assertThat(allBuchungen())
        .singleElement()
        .satisfies(b -> assertThat(b.familie().email()).isEqualTo(EMAIL));
    assertThat(loadSprechtag(f.sprechtag().id().value()).anonymisiertAm()).isPresent();
  }

  /**
   * A run that aborts after the Termine but before the remark leaves the Sprechtag due — the next
   * one repeats it and merely overwrites the Pseudonyme once more.
   */
  @Test
  void anonymisieren_afterAbortBeforeRecording_nextRunRepeatsTheSprechtag() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());
    anonymisieren.anonymisieren();
    // The abort between last Termin and remark, re-enacted: Termine anonymisiert, no remark. The
    // state cannot be produced any other way without injecting an error.
    jdbc.update("update sprechtage set anonymisiert_am = null");

    int count = anonymisieren.anonymisieren();

    assertThat(count).isEqualTo(1);
    assertThat(allBuchungen())
        .singleElement()
        .satisfies(b -> assertThat(b.familie().elternName()).matches("Eltern-[0-9a-f]{8}-001"));
    assertThat(loadSprechtag(f.sprechtag().id().value()).anonymisiertAm()).isPresent();
  }

  /**
   * As long as the Aufbewahrungsfrist runs, the Auswertung carries no remark — it should not show a
   * notice.
   */
  @Test
  void viewAuswertung_beforeExpiry_withoutAnonymisierungDate() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(29));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());
    anonymisieren.anonymisieren();

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.anonymisiertAm()).isNull();
    assertThat(auswertung.plans().get(0).rows())
        .singleElement()
        .satisfies(row -> assertThat(row.elternName()).isEqualTo("Eltern mueller"));
  }

  /**
   * After the run the date explains what the Auswertung shows (Issue #127): Pseudonyme instead of
   * names, empty Notizen — counts and rows per Lehrkraft stay, because from them the next Sprechtag
   * is planned.
   */
  @Test
  void viewAuswertung_afterTheRun_carriesTheDateOfTheRunAndTheUnchangedUtilization() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    buchen(f.lehrauftrag(), allTermine().get(2), "schmidt");
    recordAusfall.recordAusfall(List.of(allTermine().get(3).id().value()));
    abschliessen(f.sprechtag().id().value());
    UUID sprechtagId = f.sprechtag().id().value();
    SprechtagAuswertung before = viewAuswertung.viewAuswertung(sprechtagId).orElseThrow();
    assertThat(before.plans().get(0).entfallenCount()).isEqualTo(1);

    anonymisieren.anonymisieren();

    SprechtagAuswertung after = viewAuswertung.viewAuswertung(sprechtagId).orElseThrow();
    LocalDate dayOfRun = loadSprechtag(sprechtagId).anonymisiertAm().orElseThrow().toLocalDate();
    assertThat(after.anonymisiertAm()).isEqualTo(dayOfRun);
    assertThat(after.plans())
        .extracting(
            LehrkraftPlan::lehrkraftId,
            LehrkraftPlan::count,
            LehrkraftPlan::entfallenCount,
            p -> p.rows().size())
        .containsExactlyElementsOf(
            before.plans().stream()
                .map(p -> tuple(p.lehrkraftId(), p.count(), p.entfallenCount(), p.rows().size()))
                .toList());
    assertThat(after.plans().get(0).rows())
        .extracting(BuchungRow::startTime, BuchungRow::klasse, BuchungRow::fach)
        .containsExactly(
            tuple(LocalTime.of(14, 0), "5a", "Deutsch"), tuple(LocalTime.of(14, 30), "5a", "Deutsch"));
    assertThat(after.plans().get(0).rows())
        .allSatisfy(
            row -> {
              assertThat(row.elternName()).matches("Eltern-[0-9a-f]{8}-00[12]");
              assertThat(row.schuelerName()).matches("Schueler-[0-9a-f]{8}-00[12]");
              assertThat(row.notiz()).isNullOrEmpty();
            });
  }

  @Test
  void anonymisieren_secondRun_leavesTheFinishedSprechtagUntouched() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());
    anonymisieren.anonymisieren();
    String pseudonym = allBuchungen().get(0).familie().elternName();

    int count = anonymisieren.anonymisieren();

    assertThat(count).isZero();
    assertThat(allBuchungen().get(0).familie().elternName()).isEqualTo(pseudonym);
  }
}
