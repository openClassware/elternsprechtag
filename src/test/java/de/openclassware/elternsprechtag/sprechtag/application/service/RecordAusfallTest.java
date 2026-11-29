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
 * The bulk action "Lehrkraft fällt aus" (Issue #156) against a real database: the offer comes from
 * the query port of the read side, the binding check and change happen at every {@code Termin}
 * aggregate. The cascade itself — Storno of the Buchung along with it, raising both domain events —
 * stands without Spring in {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
@RecordApplicationEvents
class RecordAusfallTest extends AbstractServiceTest {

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

  private UUID buchen(UUID lehrauftrag, Termin termin) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "mueller@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  @Test
  void offer_showsBuchbareVergebeneAndEntfalleneSlots() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0));
    recordAusfall.recordAusfall(List.of(slots.get(1).id().value()));

    List<SlotRow> rows = recordAusfall.offer(f.sprechtag(), f.lehrkraft()).slots();

    assertThat(rows).hasSize(slots.size());
    assertThat(rows.get(0).state()).isEqualTo(SlotState.VERGEBEN);
    assertThat(rows.get(0).schuelerName()).isEqualTo("Lukas Müller");
    assertThat(rows.get(1).state()).isEqualTo(SlotState.ENTFALLEN);
    assertThat(rows.get(2).state()).isEqualTo(SlotState.BUCHBAR);
  }

  /** Makes the Anmeldung of the Sprechtag end — one week before with the longest Anmeldefrist. */
  private void closeAnmeldung(UUID sprechtagId) {
    Sprechtag loaded = loadSprechtag(sprechtagId);
    loaded.changeAnmeldefrist(Anmeldefrist.ofDays(Anmeldefrist.MAX_DAYS));
    sprechtage.save(loaded);
  }

  // --- Nachbuchbar (Issue #109) ------------------------------------------------------------

  @Test
  void offer_beforeAnmeldeschluss_isNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);

    assertThat(recordAusfall.offer(f.sprechtag(), f.lehrkraft()).nachbuchbar()).isTrue();
  }

  @Test
  void offer_afterAnmeldeschluss_isNotNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    closeAnmeldung(f.sprechtag());

    assertThat(recordAusfall.offer(f.sprechtag(), f.lehrkraft()).nachbuchbar()).isFalse();
  }

  @Test
  void recordAusfall_beforeAnmeldeschluss_publishesTheAusfallAsNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(events.stream(AusfallRecorded.class))
        .singleElement()
        .isEqualTo(new AusfallRecorded(List.of(BuchungId.of(buchung)), true));
  }

  @Test
  void recordAusfall_afterAnmeldeschluss_publishesTheAusfallAsNotNachbuchbar() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);
    closeAnmeldung(f.sprechtag());

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(events.stream(AusfallRecorded.class))
        .singleElement()
        .isEqualTo(new AusfallRecorded(List.of(BuchungId.of(buchung)), false));
  }

  // --- Recording an Ausfall ----------------------------------------------------------------

  @Test
  void recordAusfall_withoutBuchung_setsAvailabilityAndCountsNoAddress() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);

    Result result = recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(result).isEqualTo(new Result(1, 0));
    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.ENTFAELLT);
  }

  @Test
  void recordAusfall_withActiveBuchung_setsItStorniertAndCountsOneAddress() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), termin);

    Result result = recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(result).isEqualTo(new Result(1, 1));
    Termin loaded = termine.load(termin.id()).orElseThrow();
    assertThat(loaded.availability()).isEqualTo(Availability.ENTFAELLT);
    assertThat(loaded.activeBuchung()).isEmpty();
    assertThat(loaded.buchungen()).singleElement().extracting(Buchung::isActive).isEqualTo(false);
  }

  @Test
  void recordAusfall_twoTermineOfTheSameFamilie_countsOneAddress() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0));
    buchen(f.lehrauftrag(), slots.get(1));

    Result result =
        recordAusfall.recordAusfall(
            List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(result).isEqualTo(new Result(2, 1));
  }

  @Test
  void recordAusfall_alreadyEntfallenerTermin_isSkipped() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);
    recordAusfall.recordAusfall(List.of(termin.id().value()));

    Result secondTime = recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(secondTime).isEqualTo(new Result(0, 0));
  }

  @Test
  void recordAusfall_mixedSelection_skipsOnlyTheAlreadyEntfallenen() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = allTermine();
    recordAusfall.recordAusfall(List.of(slots.get(0).id().value()));

    Result result =
        recordAusfall.recordAusfall(
            List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(result).isEqualTo(new Result(1, 0));
  }

  @Test
  void recordAusfall_notVeroeffentlichterSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.ABGESAGT);
    Termin termin = allTermine().get(0);

    assertThatThrownBy(() -> recordAusfall.recordAusfall(List.of(termin.id().value())))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);
    assertThat(termine.load(termin.id()).orElseThrow().availability())
        .isEqualTo(Availability.VERFUEGBAR);
  }

  @Test
  void recordAusfall_emptySelection_hasNoEffect() {
    assertThat(recordAusfall.recordAusfall(List.of())).isEqualTo(new Result(0, 0));
  }

  @Test
  void recordAusfall_gebuchtBetweenSelectionAndConfirmation_becomesEntfallenWithBuchung() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    Termin termin = allTermine().get(0);
    // Simulates: the dialog was opened with a buchbarer Slot, afterwards someone else called
    // buchen.
    buchen(f.lehrauftrag(), termin);

    Result result = recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(result).isEqualTo(new Result(1, 1));
  }

  /**
   * Issue #129: the Buchung storniert along with it stays reachable under "Stornierte anzeigen" —
   * recognizable as entfallen, not as an ordinary Storno.
   */
  @Test
  void auswertung_listsTheBuchungStorniertAlongAsEntfallen() {
    Fixture f = veroeffentlichterSprechtag(SprechtagStatus.VEROEFFENTLICHT);
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0));
    UUID storniert = buchen(f.lehrauftrag(), slots.get(1));
    stornieren.stornieren(storniert, false);
    recordAusfall.recordAusfall(List.of(slots.get(0).id().value()));

    var plan = viewAuswertung.viewAuswertung(f.sprechtag()).orElseThrow().plans().get(0);

    assertThat(plan.stornierte())
        .extracting(row -> row.storniert(), row -> row.entfallen())
        .containsExactly(tuple(true, true), tuple(true, false));
  }
}
