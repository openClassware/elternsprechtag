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
  private static final LocalDate DATUM = LocalDate.of(2099, 7, 20);

  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  /** Ein veröffentlichter Sprechtag mit einer Lehrkraft und vier materialisierten Slots. */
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

  private UUID buche(UUID lehrauftrag, Termin termin, String eltern, String schueler, String notiz) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), notiz))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  @Test
  void umbuche_verschiebtFamilieZielUndNotizAufDenNeuenSlot() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte =
        buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", "Bitte pünktlich");

    UUID neue =
        umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(2).id().value()));

    assertThat(neue).isNotEqualTo(alte);
    Buchung neuBuchung =
        termine.load(slots.get(2).id()).orElseThrow().activeBuchung().orElseThrow();
    assertThat(neuBuchung.id().value()).isEqualTo(neue);
    assertThat(neuBuchung.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(neuBuchung.familie().schuelerName()).isEqualTo("Lukas Müller");
    assertThat(neuBuchung.buchungsziel().origin().value()).isEqualTo(f.lehrauftrag());
    assertThat(neuBuchung.notiz())
        .hasValueSatisfying(n -> assertThat(n.text()).isEqualTo("Bitte pünktlich"));
  }

  /** Issue #129: Die Angaben leben in der neuen Buchung weiter — die alte wäre nur eine Dublette. */
  @Test
  void umbuche_entferntDieAngabenDerAltenBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte =
        buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", "Bitte pünktlich");

    umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(2).id().value()));

    Buchung alteBuchung = termine.load(slots.get(0).id()).orElseThrow().buchungen().getFirst();
    assertThat(alteBuchung.familie().elternName()).isNotEqualTo("Eltern Müller");
    assertThat(alteBuchung.familie().schuelerName()).isNotEqualTo("Lukas Müller");
    assertThat(alteBuchung.notiz()).isEmpty();
    assertThat(alteBuchung.anonymisiertAm()).isPresent();
  }

  @Test
  void umbuche_stelltDenAltenSlotWiederFreiUndStorniertDieAlteBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);

    umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(1).id().value()));

    Termin alterTermin = termine.load(slots.get(0).id()).orElseThrow();
    assertThat(alterTermin.isBuchbar()).isTrue();
    assertThat(alterTermin.activeBuchung()).isEmpty();
    assertThat(alterTermin.buchungen())
        .filteredOn(b -> b.id().value().equals(alte))
        .singleElement()
        .extracting(Buchung::status)
        .isEqualTo(BuchungStatus.STORNIERT);
  }

  @Test
  void umbuche_lehrauftragInzwischenStillgelegt_gelingtWeiterhin() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    maintainStammdaten.lehrauftragStilllegen(f.lehrauftrag());

    UUID neue = umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(1).id().value()));

    assertThat(neue).isNotEqualTo(alte);
  }

  @Test
  void umbuche_wunschslotZwischenzeitlichVergeben_scheitertUndLaesstAlteBuchungBestehen() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    buche(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt", null);

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(1).id().value())))
        .isInstanceOf(TerminVergebenException.class);

    Termin alterTermin = termine.load(slots.get(0).id()).orElseThrow();
    assertThat(alterTermin.activeBuchung()).isPresent();
    assertThat(alterTermin.activeBuchung().orElseThrow().id().value()).isEqualTo(alte);
  }

  @Test
  void umbuche_amAbgeschlossenenSprechtag_wirdAbgewiesen() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    schliesseAb(f.sprechtag().id().value());

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(1).id().value())))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);
  }

  @Test
  void umbuche_unbekannteBuchung_wirdAbgewiesen() {
    veroeffentlichterSprechtag();

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(
                    new UmbuchenRequest(UUID.randomUUID(), alleTermine().get(0).id().value())))
        .isInstanceOf(BuchungNotFoundException.class);
  }

  @Test
  void umbuche_bereitsUmgebuchteBuchungEinZweitesMal_scheitertMitBegruendung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(1).id().value()));

    // Der alte Browser-Tab des Organizers klickt dieselbe Zeile noch einmal.
    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(alte, slots.get(2).id().value())))
        .isInstanceOf(BuchungAlreadyStorniertException.class);
  }

  @Test
  void umbuche_wunschslotAndererLehrkraft_wirdAbgewiesenUndLaesstAlteBuchungBestehen() {
    // Ein Wechsel der Lehrkraft ist ausdrücklich kein Umbuchen (Umbuchen-Javadoc). Der
    // Umbuchen-Dialog bietet nur Slots derselben Lehrkraft an, aber die Domäne selbst — nicht nur
    // die Oberfläche — muss das verhindern: Termin.buche() vergleicht die Lehrkraft des Ziel-Slots
    // mit der eingefrorenen Lehrkraft des Buchungsziels, bevor überhaupt storniert wird.
    UUID klasse = persistKlasse("5a");
    UUID berg = persistLehrkraft("Anna", "Berg", "BER");
    UUID adler = persistLehrkraft("Carl", "Adler", "ADL");
    UUID bergAuftrag = persistLehrauftrag(berg, klasse, persistFach("Deutsch", "D"));
    persistLehrauftrag(adler, klasse, persistFach("Mathe", "M"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    Termin bergSlot = termineVon(berg).get(0);
    Termin adlerSlot = termineVon(adler).get(0);
    UUID alte = buche(bergAuftrag, bergSlot, "Eltern Müller", "Lukas Müller", null);

    assertThatThrownBy(() -> umbuchen.umbuchen(new UmbuchenRequest(alte, adlerSlot.id().value())))
        .isInstanceOf(ForeignLehrkraftException.class);

    Termin alterTermin = termine.load(bergSlot.id()).orElseThrow();
    assertThat(alterTermin.activeBuchung()).isPresent();
    assertThat(alterTermin.activeBuchung().orElseThrow().id().value()).isEqualTo(alte);
    assertThat(termine.load(adlerSlot.id()).orElseThrow().activeBuchung()).isEmpty();
  }

  @Test
  void freieSlots_liefertNurBuchbareSlotsDerselbenLehrkraft() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    UUID alte = buche(f.lehrauftrag(), slots.get(0), "Eltern Müller", "Lukas Müller", null);
    buche(f.lehrauftrag(), slots.get(1), "Eltern Schmidt", "Mia Schmidt", null);

    List<SlotOption> optionen = umbuchen.buchbareSlots(alte);

    assertThat(optionen)
        .extracting(SlotOption::terminId)
        .containsExactly(slots.get(2).id().value(), slots.get(3).id().value());
  }
}
