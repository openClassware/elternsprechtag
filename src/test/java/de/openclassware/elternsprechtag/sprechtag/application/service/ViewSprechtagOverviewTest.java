package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Anonymisieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.Datenfrist;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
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

/**
 * The early warning before the Anonymisierung in the Sprechtag list (Issue #128) against a real
 * database, with the default Aufbewahrungsfrist of 30 days. The Sprechtage end at 15:00 — the last
 * day of the Aufbewahrungsfrist is thereby the same calendar day 30 days later. The edge cases of
 * the date calculation stand without Spring in {@code SprechtagTest}.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
class ViewSprechtagOverviewTest extends AbstractServiceTest {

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

  /** The row of a Sprechtag in the list of the Organizer. */
  private SprechtagRow rowOf(UUID id) {
    return viewSprechtagOverview.all().stream()
        .filter(row -> row.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  /**
   * As long as the run has not covered the Sprechtag, the list names the last day of the
   * Aufbewahrungsfrist.
   */
  @Test
  void abgeschlossenBeforeTheRun_namesTheLastDayOfTheAufbewahrungsfrist() {
    LocalDate date = LocalDate.now().minusDays(10);
    Fixture f = veroeffentlichterSprechtag(date);
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());

    SprechtagRow row = rowOf(f.sprechtag().id().value());

    assertThat(row.datenfrist())
        .isEqualTo(new Datenfrist(Datenfrist.Type.AVAILABLE_UNTIL, date.plusDays(30)));
  }

  /**
   * The Aufbewahrungsfrist also applies to the abgesagter Sprechtag — its Angaben are dropped just
   * the same.
   */
  @Test
  void abgesagtBeforeTheRun_namesTheLastDayOfTheAufbewahrungsfrist() {
    LocalDate date = LocalDate.now().minusDays(10);
    Fixture f = veroeffentlichterSprechtag(date);
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    absagen.absagen(f.sprechtag().id().value());

    SprechtagRow row = rowOf(f.sprechtag().id().value());

    assertThat(row.datenfrist())
        .isEqualTo(new Datenfrist(Datenfrist.Type.AVAILABLE_UNTIL, date.plusDays(30)));
  }

  /**
   * The run does not ask about Buchungen, so neither does the list: a Sprechtag that was abgesagt
   * before anybody made a Buchung warns like any other.
   */
  @Test
  void abgesagtWithoutBuchung_stillWarns() {
    LocalDate date = LocalDate.now().plusDays(5);
    Fixture f = veroeffentlichterSprechtag(date);
    absagen.absagen(f.sprechtag().id().value());

    SprechtagRow row = rowOf(f.sprechtag().id().value());

    assertThat(row.datenfrist())
        .isEqualTo(new Datenfrist(Datenfrist.Type.AVAILABLE_UNTIL, date.plusDays(30)));
  }

  /** After the run the same place names the day on which it finished the Sprechtag. */
  @Test
  void afterTheRun_namesTheDayOfTheAnonymisierung() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());
    anonymisieren.anonymisieren();

    SprechtagRow row = rowOf(f.sprechtag().id().value());

    assertThat(row.datenfrist())
        .isEqualTo(new Datenfrist(Datenfrist.Type.REMOVED_ON, LocalDate.now()));
  }

  /**
   * A run that aborts before the remark has already anonymisiert the Termine — the list
   * nevertheless only switches with the remark and keeps warning until then.
   */
  @Test
  void afterAnAbortedRun_keepsWarning() {
    LocalDate date = LocalDate.now().minusDays(31);
    Fixture f = veroeffentlichterSprechtag(date);
    buchen(f.lehrauftrag(), allTermine().get(0), "mueller");
    abschliessen(f.sprechtag().id().value());
    anonymisieren.anonymisieren();
    // The abort between last Termin and remark, re-enacted as in AnonymisierenTest.
    jdbc.update("update sprechtage set anonymisiert_am = null");

    SprechtagRow row = rowOf(f.sprechtag().id().value());

    assertThat(row.datenfrist())
        .isEqualTo(new Datenfrist(Datenfrist.Type.AVAILABLE_UNTIL, date.plusDays(30)));
  }

  /** Entwürfe and veröffentlichte ones are not reached by the run — they carry no early warning. */
  @Test
  void entwurfAndVeroeffentlicht_withoutWarning() {
    UUID klasse = persistKlasse("6b");
    Sprechtag entwurf =
        persistSprechtag(
            "Entwurf", LocalDate.now().minusDays(40), LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    Sprechtag veroeffentlicht =
        persistSprechtag(
            "Veröffentlicht", LocalDate.now().plusDays(3), LocalTime.of(14, 0), LocalTime.of(15, 0),
            15, SprechtagStatus.VEROEFFENTLICHT, klasse);

    assertThat(rowOf(entwurf.id().value()).datenfrist()).isNull();
    assertThat(rowOf(veroeffentlicht.id().value()).datenfrist()).isNull();
  }
}
