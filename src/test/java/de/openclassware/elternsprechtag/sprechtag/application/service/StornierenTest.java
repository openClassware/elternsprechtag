package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * The Storno by the Organizer against a real database: what is checked here hangs on the commit and
 * on the preconditions of the use case — the idempotence of the aggregate itself stands without
 * Spring in {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
class StornierenTest extends AbstractServiceTest {

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  /** A veröffentlichter Sprechtag with one Lehrkraft and four Slots created. */
  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  private Fixture veroeffentlichterSprechtag() {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            DATE,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, klasse, lehrauftrag, lehrkraft);
  }

  private UUID buchen(UUID lehrauftrag, Termin termin, String eltern, String schueler) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  private SprechtagAuswertung auswertung(Fixture f) {
    return viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();
  }

  @Test
  void stornieren_setsBuchungStorniertAndReleasesTheTermin() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    Termin reloaded = termine.load(termin.id()).orElseThrow();
    assertThat(reloaded.isBuchbar()).isTrue();
    assertThat(reloaded.activeBuchung()).isEmpty();
    // The record is kept — it only disappears from the plan.
    assertThat(reloaded.buchungen())
        .singleElement()
        .extracting(Buchung::status)
        .isEqualTo(BuchungStatus.STORNIERT);
  }

  /**
   * Issue #129: the deletion request before the Sprechtag — Storno and entfernte Angaben in one go.
   */
  @Test
  void stornieren_withEntfernteAngaben_releasesTheTerminAndReplacesTheFamilie() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, true);

    Termin reloaded = termine.load(termin.id()).orElseThrow();
    assertThat(reloaded.isBuchbar()).isTrue();
    Buchung storniert = reloaded.buchungen().getFirst();
    assertThat(storniert.status()).isEqualTo(BuchungStatus.STORNIERT);
    assertThat(storniert.familie().elternName()).startsWith("Eltern-").isNotEqualTo("Eltern Müller");
    assertThat(storniert.familie().email()).isNotEqualTo("eltern@example.com");
    assertThat(storniert.anonymisiertAm()).isPresent();
  }

  @Test
  void stornieren_withoutEntfernteAngaben_keepsTheFamilie() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    Buchung storniert = termine.load(termin.id()).orElseThrow().buchungen().getFirst();
    assertThat(storniert.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(storniert.anonymisiertAm()).isEmpty();
  }

  @Test
  void stornieren_unknownBuchung_isRejected() {
    veroeffentlichterSprechtag();

    assertThatThrownBy(() -> stornieren.stornieren(UUID.randomUUID(), false))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  @Test
  void stornieren_secondTime_failsAndLeavesTheNewlyGebuchtenTerminVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID first = buchen(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");
    stornieren.stornieren(first, false);
    // The released Slot becomes vergeben to another Familie immediately.
    UUID second =
        buchen(f.lehrauftrag(), termine.load(termin.id()).orElseThrow(), "Eltern Schmidt", "Mia");

    // The Organizer's old browser tab clicks the same row once more.
    assertThatThrownBy(() -> stornieren.stornieren(first, false))
        .isInstanceOf(BuchungAlreadyStorniertException.class);

    Termin reloaded = termine.load(termin.id()).orElseThrow();
    assertThat(reloaded.isBuchbar()).as("the fresh Buchung must not be lost").isFalse();
    assertThat(reloaded.activeBuchung().orElseThrow().id().value()).isEqualTo(second);
  }

  @Test
  void stornieren_atAbgeschlossenerSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag();
    UUID buchung =
        buchen(f.lehrauftrag(), allTermine().get(0), "Eltern Müller", "Lukas Müller");
    abschliessen(f.sprechtag().id().value());

    // Past the user interface at the service: the Auswertung route is reachable by URL.
    assertThatThrownBy(() -> stornieren.stornieren(buchung, false))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);

    assertThat(allBuchungen()).singleElement().satisfies(b -> assertThat(b.isActive()).isTrue());
  }

  @Test
  void stornieren_removesTheRowFromTheAuswertungAndLowersTheCount() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID buchung = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller");
    buchen(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt");

    stornieren.stornieren(buchung, false);

    LehrkraftPlan plan = auswertung(f).plans().get(0);
    assertThat(plan.count()).isEqualTo(1);
    assertThat(plan.rows())
        .extracting(BuchungRow::schuelerName)
        .containsExactly("Mia Schmidt");
  }

  @Test
  void auswertung_carriesBuchungIdAndSprechtagStatus() {
    Fixture f = veroeffentlichterSprechtag();
    UUID buchung =
        buchen(f.lehrauftrag(), allTermine().get(0), "Eltern Müller", "Lukas Müller");

    SprechtagAuswertung auswertung = auswertung(f);

    assertThat(auswertung.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(auswertung.plans().get(0).rows())
        .extracting(BuchungRow::buchungId)
        .containsExactly(buchung);
  }

  @Test
  void buchenStornierenBuchenAgain_theSlotIsOpenToElternAgain() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    // The Eltern route reports the Slot as buchbar again …
    assertThat(slot(f, termin).buchbar()).isTrue();
    // … and a Buchung on it succeeds.
    UUID second =
        buchen(f.lehrauftrag(), termine.load(termin.id()).orElseThrow(), "Eltern Schmidt", "Mia");
    assertThat(second).isNotEqualTo(buchung);
    assertThat(slot(f, termin).buchbar()).isFalse();
  }

  private SlotOption slot(Fixture f, Termin termin) {
    return viewBuchungOptions
        .loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse())
        .get(0)
        .slots()
        .stream()
        .filter(candidate -> candidate.terminId().equals(termin.id().value()))
        .findFirst()
        .orElseThrow();
  }
}
