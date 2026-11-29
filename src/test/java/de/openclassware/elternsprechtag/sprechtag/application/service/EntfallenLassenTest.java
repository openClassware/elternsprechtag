package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.Result;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotState;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.AusfallRecorded;
import de.openclassware.elternsprechtag.sprechtag.domain.Availability;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Die Sammelaktion „Lehrkraft fällt aus" (Issue #156) gegen eine echte Datenbank: Das Angebot kommt
 * aus dem Lesewege-Query-Port, verbindlich geprüft und geändert wird an jedem {@code Termin}-
 * Aggregat. Die Kaskade selbst — Buchung mit-stornieren, beide Ereignisse melden — steht ohne
 * Spring in {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
@RecordApplicationEvents
class EntfallenLassenTest extends AbstractServiceTest {

  @Autowired private ApplicationEvents events;

  private record Fixture(UUID sprechtag, UUID lehrkraft, UUID lehrauftrag) {}

  private Fixture veroeffentlichterSprechtag(SprechtagStatus status) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    var sprechtag =
        persistSprechtag(
            "Frühling",
            LocalDate.now().plusDays(7),
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    if (status == SprechtagStatus.ABGESAGT) {
      absagen.absagen(sprechtag.id().value());
    }
    return new Fixture(sprechtag.id().value(), lehrkraft, lehrauftrag);
  }

  private UUID buche(UUID lehrauftrag, Termin termin) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "mueller@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  @Test
  void slots_zeigtFreieGebuchteUndEntfalleneSlots() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = alleTermine();
    buche(f.lehrauftrag(), slots.get(0));
    entfallenLassen.recordAusfall(List.of(slots.get(1).id().value()));

    List<SlotRow> zeilen = entfallenLassen.offer(f.sprechtag(), f.lehrkraft()).slots();

    assertThat(zeilen).hasSize(slots.size());
    assertThat(zeilen.get(0).state()).isEqualTo(SlotState.VERGEBEN);
    assertThat(zeilen.get(0).schuelerName()).isEqualTo("Lukas Müller");
    assertThat(zeilen.get(1).state()).isEqualTo(SlotState.ENTFALLEN);
    assertThat(zeilen.get(2).state()).isEqualTo(SlotState.BUCHBAR);
  }

  /** Lässt die Anmeldung des Sprechtags enden — eine Woche vorher mit der längsten Frist. */
  private void schliesseAnmeldung(UUID sprechtagId) {
    Sprechtag geladen = ladeSprechtag(sprechtagId);
    geladen.changeAnmeldefrist(Anmeldefrist.ofDays(Anmeldefrist.MAX_DAYS));
    sprechtage.save(geladen);
  }

  // --- Nachbuchbar (Issue #109) -----------------------------------------------------------

  @Test
  void angebot_vorDemAnmeldeschluss_istNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);

    assertThat(entfallenLassen.offer(f.sprechtag(), f.lehrkraft()).nachbuchbar()).isTrue();
  }

  @Test
  void angebot_nachDemAnmeldeschluss_istNichtNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    schliesseAnmeldung(f.sprechtag());

    assertThat(entfallenLassen.offer(f.sprechtag(), f.lehrkraft()).nachbuchbar()).isFalse();
  }

  @Test
  void entfallenLassen_vorDemAnmeldeschluss_meldetDenAusfallAlsNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin);

    entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(events.stream(AusfallRecorded.class))
        .singleElement()
        .isEqualTo(new AusfallRecorded(List.of(BuchungId.of(buchung)), true));
  }

  @Test
  void entfallenLassen_nachDemAnmeldeschluss_meldetDenAusfallAlsNichtNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);
    UUID buchung = buche(f.lehrauftrag(), termin);
    schliesseAnmeldung(f.sprechtag());

    entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(events.stream(AusfallRecorded.class))
        .singleElement()
        .isEqualTo(new AusfallRecorded(List.of(BuchungId.of(buchung)), false));
  }

  // --- Entfallen lassen -------------------------------------------------------------------

  @Test
  void entfallenLassen_ohneBuchung_setztVerfuegbarkeitUndZaehltKeineAdresse() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);

    Result ergebnis = entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(ergebnis).isEqualTo(new Result(1, 0));
    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.ENTFAELLT);
  }

  @Test
  void entfallenLassen_mitAktiverBuchung_storniertUndZaehltEineAdresse() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);
    buche(f.lehrauftrag(), termin);

    Result ergebnis = entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(ergebnis).isEqualTo(new Result(1, 1));
    Termin geladen = termine.load(termin.id()).orElseThrow();
    assertThat(geladen.availability()).isEqualTo(Availability.ENTFAELLT);
    assertThat(geladen.activeBuchung()).isEmpty();
    assertThat(geladen.buchungen()).singleElement().extracting(Buchung::isActive).isEqualTo(false);
  }

  @Test
  void entfallenLassen_zweiTermineDerselbenFamilie_zaehltEineAdresse() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = alleTermine();
    buche(f.lehrauftrag(), slots.get(0));
    buche(f.lehrauftrag(), slots.get(1));

    Result ergebnis =
        entfallenLassen.recordAusfall(
            List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(ergebnis).isEqualTo(new Result(2, 1));
  }

  @Test
  void entfallenLassen_bereitsEntfallenerTermin_wirdUebersprungen() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);
    entfallenLassen.recordAusfall(List.of(termin.id().value()));

    Result zweitesMal = entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(zweitesMal).isEqualTo(new Result(0, 0));
  }

  @Test
  void entfallenLassen_gemischteAuswahl_ueberspringtNurDenBereitsEntfallenen() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = alleTermine();
    entfallenLassen.recordAusfall(List.of(slots.get(0).id().value()));

    Result ergebnis =
        entfallenLassen.recordAusfall(
            List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(ergebnis).isEqualTo(new Result(1, 0));
  }

  @Test
  void entfallenLassen_nichtVeroeffentlichterSprechtag_wirdAbgelehnt() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.ABGESAGT);
    Termin termin = alleTermine().get(0);

    assertThatThrownBy(() -> entfallenLassen.recordAusfall(List.of(termin.id().value())))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);
    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.VERFUEGBAR);
  }

  @Test
  void entfallenLassen_leereAuswahl_bleibtOhneEffekt() {
    assertThat(entfallenLassen.recordAusfall(List.of())).isEqualTo(new Result(0, 0));
  }

  @Test
  void entfallenLassen_zwischenAuswahlUndBestaetigungFrischGebucht_entfaelltMitBuchung() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = alleTermine().get(0);
    // Simuliert: Dialog wurde mit freiem Slot geöffnet, danach hat jemand anders gebucht.
    buche(f.lehrauftrag(), termin);

    Result ergebnis = entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(ergebnis).isEqualTo(new Result(1, 1));
  }

  /**
   * Issue #129: Die mit-stornierte Buchung bleibt unter „Stornierte anzeigen" erreichbar — als
   * entfallen erkennbar, nicht als gewöhnliches Storno.
   */
  @Test
  void auswertung_fuehrtDieMitStornierteBuchungAlsEntfallen() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = alleTermine();
    buche(f.lehrauftrag(), slots.get(0));
    UUID storniert = buche(f.lehrauftrag(), slots.get(1));
    stornieren.stornieren(storniert, false);
    entfallenLassen.recordAusfall(List.of(slots.get(0).id().value()));

    var plan = auswerten.viewAuswertung(f.sprechtag()).orElseThrow().plans().get(0);

    assertThat(plan.stornierte())
        .extracting(zeile -> zeile.storniert(), zeile -> zeile.entfallen())
        .containsExactly(tuple(true, true), tuple(true, false));
  }
}
