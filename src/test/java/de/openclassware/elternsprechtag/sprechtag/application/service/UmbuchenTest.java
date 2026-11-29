package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.UmbuchenRequest;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.ForeignLehrkraftException;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Das Organizer-Umbuchen gegen eine echte Datenbank: Storno und Neubuchung in einem Zug, gegen das
 * Buchungsziel der alten Buchung, nicht neu aus der Schulorganisation geholt (ADR 0005).
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class UmbuchenTest extends AbstractServiceTest {

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  /** Ein veröffentlichter Sprechtag mit einer Lehrkraft und vier materialisierten Slots. */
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

  private UUID buchen(
      UUID lehrauftrag, Termin termin, String eltern, String schueler, String notiz) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), notiz))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  @Test
  void umbuchen_movesFamilieBuchungszielAndNotizToTheNewSlot() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId =
        buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", "Bitte pünktlich");

    UUID newId =
        umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(2).id().value()));

    assertThat(newId).isNotEqualTo(oldId);
    Buchung newBuchung =
        termine.load(slots.get(2).id()).orElseThrow().activeBuchung().orElseThrow();
    assertThat(newBuchung.id().value()).isEqualTo(newId);
    assertThat(newBuchung.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(newBuchung.familie().schuelerName()).isEqualTo("Lukas Müller");
    assertThat(newBuchung.buchungsziel().origin().value()).isEqualTo(f.lehrauftrag());
    assertThat(newBuchung.notiz())
        .hasValueSatisfying(n -> assertThat(n.text()).isEqualTo("Bitte pünktlich"));
  }

  /** Issue #129: Die Angaben leben in der neuen Buchung weiter — die alte wäre nur eine Dublette. */
  @Test
  void umbuchen_removesTheAngabenOfTheOldBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId =
        buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", "Bitte pünktlich");

    umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(2).id().value()));

    Buchung oldBuchung = termine.load(slots.get(0).id()).orElseThrow().buchungen().getFirst();
    assertThat(oldBuchung.familie().elternName()).isNotEqualTo("Eltern Müller");
    assertThat(oldBuchung.familie().schuelerName()).isNotEqualTo("Lukas Müller");
    assertThat(oldBuchung.notiz()).isEmpty();
    assertThat(oldBuchung.anonymisiertAm()).isPresent();
  }

  @Test
  void umbuchen_releasesTheOldSlotAndSetsTheOldBuchungStorniert() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);

    umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(1).id().value()));

    Termin oldTermin = termine.load(slots.get(0).id()).orElseThrow();
    assertThat(oldTermin.isBuchbar()).isTrue();
    assertThat(oldTermin.activeBuchung()).isEmpty();
    assertThat(oldTermin.buchungen())
        .filteredOn(b -> b.id().value().equals(oldId))
        .singleElement()
        .extracting(Buchung::status)
        .isEqualTo(BuchungStatus.STORNIERT);
  }

  @Test
  void umbuchen_lehrauftragStillgelegtInTheMeantime_stillSucceeds() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    maintainStammdaten.lehrauftragStilllegen(f.lehrauftrag());

    UUID newId = umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(1).id().value()));

    assertThat(newId).isNotEqualTo(oldId);
  }

  @Test
  void umbuchen_selectedSlotVergebenInTheMeantime_failsAndLeavesTheOldBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    buchen(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt", null);

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(1).id().value())))
        .isInstanceOf(TerminVergebenException.class);

    Termin oldTermin = termine.load(slots.get(0).id()).orElseThrow();
    assertThat(oldTermin.activeBuchung()).isPresent();
    assertThat(oldTermin.activeBuchung().orElseThrow().id().value()).isEqualTo(oldId);
  }

  @Test
  void umbuchen_atAbgeschlossenerSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    abschliessen(f.sprechtag().id().value());

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(1).id().value())))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);
  }

  @Test
  void umbuchen_unknownBuchung_isRejected() {
    veroeffentlichterSprechtag();

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(
                    new UmbuchenRequest(UUID.randomUUID(), allTermine().get(0).id().value())))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  @Test
  void umbuchen_alreadyUmgebuchteBuchungASecondTime_failsWithReason() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(1).id().value()));

    // Der alte Browser-Tab des Organizers klickt dieselbe Zeile noch einmal.
    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(oldId, slots.get(2).id().value())))
        .isInstanceOf(BuchungAlreadyStorniertException.class);
  }

  @Test
  void umbuchen_selectedSlotOfAnotherLehrkraft_isRejectedAndLeavesTheOldBuchung() {
    // Ein Wechsel der Lehrkraft ist ausdrücklich kein Umbuchen (Umbuchen-Javadoc). Der
    // Umbuchen-Dialog bietet nur Slots derselben Lehrkraft an, aber die Domäne selbst — nicht nur
    // die Oberfläche — muss das verhindern: Termin.buche() vergleicht die Lehrkraft des Ziel-Slots
    // mit der eingefrorenen Lehrkraft des Buchungsziels, bevor überhaupt storniert wird.
    UUID klasse = persistKlasse("5a");
    UUID berg = persistLehrkraft("Anna", "Berg", "BER");
    UUID adler = persistLehrkraft("Carl", "Adler", "ADL");
    UUID bergLehrauftrag = persistLehrauftrag(berg, klasse, persistFach("Deutsch", "D"));
    persistLehrauftrag(adler, klasse, persistFach("Mathe", "M"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    Termin bergSlot = termineOf(berg).get(0);
    Termin adlerSlot = termineOf(adler).get(0);
    UUID oldId = buchen(bergLehrauftrag, bergSlot, "Eltern Müller", "Lukas Müller", null);

    assertThatThrownBy(() -> umbuchen.umbuchen(new UmbuchenRequest(oldId, adlerSlot.id().value())))
        .isInstanceOf(ForeignLehrkraftException.class);

    Termin oldTermin = termine.load(bergSlot.id()).orElseThrow();
    assertThat(oldTermin.activeBuchung()).isPresent();
    assertThat(oldTermin.activeBuchung().orElseThrow().id().value()).isEqualTo(oldId);
    assertThat(termine.load(adlerSlot.id()).orElseThrow().activeBuchung()).isEmpty();
  }

  @Test
  void buchbareSlots_returnsOnlyBuchbareSlotsOfTheSameLehrkraft() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID oldId = buchen(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    buchen(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt", null);

    List<SlotOption> options = umbuchen.buchbareSlots(oldId);

    assertThat(options)
        .extracting(SlotOption::terminId)
        .containsExactly(slots.get(2).id().value(), slots.get(3).id().value());
  }
}
