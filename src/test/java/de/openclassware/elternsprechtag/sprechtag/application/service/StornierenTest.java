package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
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
 * Das Organizer-Storno gegen eine echte Datenbank: Was hier geprüft wird, hängt am Commit und an
 * den Vorbedingungen des Use Case — die Idempotenz des Aggregats selbst steht ohne Spring in
 * {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class StornierenTest extends AbstractServiceTest {

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATUM = LocalDate.of(2099, 7, 20);

  /** Ein veröffentlichter Sprechtag mit einer Lehrkraft und vier materialisierten Slots. */
  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  private Fixture veroeffentlichterSprechtag() {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            DATUM,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, klasse, lehrauftrag, lehrkraft);
  }

  private UUID buche(UUID lehrauftrag, Termin termin, String eltern, String schueler) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  private SprechtagAuswertung auswertung(Fixture f) {
    return auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();
  }

  @Test
  void storniere_setztBuchungAufStorniertUndGibtDenTerminFrei() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    Termin neu = termine.load(termin.id()).orElseThrow();
    assertThat(neu.isBuchbar()).isTrue();
    assertThat(neu.activeBuchung()).isEmpty();
    // Der Datensatz bleibt erhalten — er verschwindet nur aus dem Plan.
    assertThat(neu.buchungen())
        .singleElement()
        .extracting(Buchung::status)
        .isEqualTo(BuchungStatus.STORNIERT);
  }

  /** Issue #129: das Löschverlangen vor dem Sprechtag — Storno und entfernte Angaben in einem Zug. */
  @Test
  void storniere_mitEntferntenAngaben_gibtDenTerminFreiUndErsetztDieFamilie() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, true);

    Termin neu = termine.load(termin.id()).orElseThrow();
    assertThat(neu.isBuchbar()).isTrue();
    Buchung storniert = neu.buchungen().getFirst();
    assertThat(storniert.status()).isEqualTo(BuchungStatus.STORNIERT);
    assertThat(storniert.familie().elternName()).startsWith("Eltern-").isNotEqualTo("Eltern Müller");
    assertThat(storniert.familie().email()).isNotEqualTo("eltern@example.com");
    assertThat(storniert.anonymisiertAm()).isPresent();
  }

  @Test
  void storniere_ohneEntfernteAngaben_behaeltDieFamilie() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    Buchung storniert = termine.load(termin.id()).orElseThrow().buchungen().getFirst();
    assertThat(storniert.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(storniert.anonymisiertAm()).isEmpty();
  }

  @Test
  void storniere_unbekannteBuchung_wirdAbgewiesen() {
    veroeffentlichterSprechtag();

    assertThatThrownBy(() -> stornieren.stornieren(UUID.randomUUID(), false))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  @Test
  void storniere_zweitesMal_scheitertUndLaesstDenNeuGebuchtenTerminBelegt() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    UUID erste = buche(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");
    stornieren.stornieren(erste, false);
    // Der frei gewordene Slot wird sofort von einer anderen Familie belegt.
    UUID zweite =
        buche(f.lehrauftrag(), termine.load(termin.id()).orElseThrow(), "Eltern Schmidt", "Mia");

    // Der alte Browser-Tab des Organizers klickt dieselbe Zeile noch einmal.
    assertThatThrownBy(() -> stornieren.stornieren(erste, false))
        .isInstanceOf(BuchungAlreadyStorniertException.class);

    Termin neu = termine.load(termin.id()).orElseThrow();
    assertThat(neu.isBuchbar()).as("die frische Buchung darf nicht verloren gehen").isFalse();
    assertThat(neu.activeBuchung().orElseThrow().id().value()).isEqualTo(zweite);
  }

  @Test
  void storniere_amAbgeschlossenenSprechtag_wirdAbgewiesen() {
    Fixture f = veroeffentlichterSprechtag();
    UUID buchung =
        buche(f.lehrauftrag(), alleTermine().get(0), "Eltern Müller", "Lukas Müller");
    schliesseAb(f.sprechtag().id().value());

    // Am Service vorbei an der Oberfläche: Die Auswertungs-Route ist per URL erreichbar.
    assertThatThrownBy(() -> stornieren.stornieren(buchung, false))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);

    assertThat(alleBuchungen()).singleElement().satisfies(b -> assertThat(b.isActive()).isTrue());
  }

  @Test
  void storniere_entferntDieZeileAusDerAuswertungUndSenktDenZaehler() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID buchung = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller");
    buche(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt");

    stornieren.stornieren(buchung, false);

    LehrkraftPlan plan = auswertung(f).plans().get(0);
    assertThat(plan.count()).isEqualTo(1);
    assertThat(plan.rows())
        .extracting(BuchungRow::schuelerName)
        .containsExactly("Mia Schmidt");
  }

  @Test
  void auswertung_traegtBuchungsIdUndSprechtagStatus() {
    Fixture f = veroeffentlichterSprechtag();
    UUID buchung =
        buche(f.lehrauftrag(), alleTermine().get(0), "Eltern Müller", "Lukas Müller");

    SprechtagAuswertung auswertung = auswertung(f);

    assertThat(auswertung.status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(auswertung.plans().get(0).rows())
        .extracting(BuchungRow::buchungId)
        .containsExactly(buchung);
  }

  @Test
  void buchenStornierenErneutBuchen_derSlotStehtElternWiederOffen() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin, "Eltern Müller", "Lukas Müller");

    stornieren.stornieren(buchung, false);

    // Die Eltern-Strecke meldet den Slot wieder als frei …
    assertThat(slot(f, termin).buchbar()).isTrue();
    // … und eine Buchung darauf gelingt.
    UUID zweite =
        buche(f.lehrauftrag(), termine.load(termin.id()).orElseThrow(), "Eltern Schmidt", "Mia");
    assertThat(zweite).isNotEqualTo(buchung);
    assertThat(slot(f, termin).buchbar()).isFalse();
  }

  private SlotOption slot(Fixture f, Termin termin) {
    return buchungsoptionen
        .loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse())
        .get(0)
        .slots()
        .stream()
        .filter(kandidat -> kandidat.terminId().equals(termin.id().value()))
        .findFirst()
        .orElseThrow();
  }
}
