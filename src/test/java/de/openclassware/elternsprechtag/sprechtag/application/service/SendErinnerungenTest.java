package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Der tägliche Erinnerungs-Scheduler (Issue #107) gegen eine echte Datenbank: Kandidaten kommen
 * aus den Query-Ports, verbindlich geprüft und markiert wird an jedem {@code Termin}-Aggregat. Die
 * Fälligkeitsregel selbst — „verfallen statt nachholen" — steht ohne Spring in
 * {@code ErinnerungLeadTimeTest}.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class SendErinnerungenTest extends AbstractServiceTest {

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  /** Ein veröffentlichter Sprechtag am gewünschten Datum mit einem materialisierten Slot. */
  private Fixture veroeffentlichterSprechtag(LocalDate date, ErinnerungLeadTime leadTime) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            null,
            date,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            leadTime,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  /**
   * Über den Organizer-Nachtrag statt den Elternlink: Für die Erinnerung ist der Weg der Buchung
   * gleichgültig, und nur der Nachtrag bleibt auch am Sprechtag selbst offen (Issue #122).
   */
  private UUID buchen(UUID lehrauftrag, Termin termin) {
    nachtragen.nachtragen(
        new NachtragenRequest(
            "Eltern Müller",
            "Lukas Müller",
            "mueller@example.com",
            List.of(new NachtragenWunsch(lehrauftrag, termin.id().value(), null))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  @Test
  void sendErinnerungen_marksTheDueBuchungAndCountsIt() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), allTermine().get(0));

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isEqualTo(1);
    assertThat(allBuchungen())
        .singleElement()
        .extracting(Buchung::erinnerungSentAt)
        .satisfies(timestamp -> assertThat(timestamp).isPresent());
  }

  @Test
  void sendErinnerungen_secondTime_sendsNoneAgain() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), allTermine().get(0));
    sendErinnerungen.sendErinnerungen();

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
  }

  @Test
  void sendErinnerungen_leadTimeNotYetDue_sendsNone() {
    // Drei Tage Vorlauf, aber der Sprechtag ist erst in zwei Tagen — noch nicht dran.
    Fixture f =
        veroeffentlichterSprechtag(LocalDate.now().plusDays(2), ErinnerungLeadTime.DREI_TAGE);
    buchen(f.lehrauftrag(), allTermine().get(0));

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
    assertThat(allBuchungen()).singleElement().satisfies(b -> assertThat(b.erinnerungSentAt())
        .isEmpty());
  }

  @Test
  void sendErinnerungen_leadTimeAlreadyPassed_doesNotCatchUp() {
    // "Verfallen statt nachholen": Der fällige Tag liegt in der Vergangenheit — ein ausgefallener
    // Lauf wird nicht nachgeholt.
    Fixture f = veroeffentlichterSprechtag(LocalDate.now(), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), allTermine().get(0));

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
  }

  @Test
  void sendErinnerungen_withoutErinnerungLeadTime_sendsNone() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.KEINE);
    buchen(f.lehrauftrag(), allTermine().get(0));

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
  }

  @Test
  void sendErinnerungen_stornierteBuchung_sendsNone() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    UUID buchung = buchen(f.lehrauftrag(), allTermine().get(0));
    stornieren.stornieren(buchung, false);

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
  }

  @Test
  void sendErinnerungen_abgesagterSprechtag_sendsNone() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), allTermine().get(0));
    absagen.absagen(f.sprechtag().id().value());

    int count = sendErinnerungen.sendErinnerungen();

    assertThat(count).isZero();
  }

  @Test
  void sendErinnerungen_withoutDueBuchung_hasNoEffect() {
    veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    // Kein Buchen — der freie Slot ist kein Kandidat.

    assertThat(sendErinnerungen.sendErinnerungen()).isZero();
  }
}
