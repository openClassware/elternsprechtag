package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStillActiveException;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Die Einzelaktion „Angaben entfernen" gegen eine echte Datenbank (Issue #129). Die Regelmatrix
 * selbst — wann eine Zusage unberührt bleibt, dass ein zweiter Aufruf nichts tut — steht ohne
 * Spring in {@code TerminTest}; hier geht es darum, dass der Use Case den Sprechtag-Status richtig
 * hineinreicht und das Ergebnis festgeschrieben wird.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class AngabenEntfernenTest extends AbstractServiceTest {

  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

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
    return new Fixture(sprechtag, lehrauftrag);
  }

  private UUID buchen(UUID lehrauftrag, Termin termin) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), "Anliegen"))));
    return termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();
  }

  private Buchung loaded(Termin termin) {
    return termine.load(termin.id()).orElseThrow().buchungen().getFirst();
  }

  @Test
  void angabenEntfernen_stornierteBuchung_replacesTheFamilie() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);
    stornieren.stornieren(buchung, false);

    angabenEntfernen.angabenEntfernen(buchung);

    Buchung afterwards = loaded(termin);
    assertThat(afterwards.familie().elternName()).isNotEqualTo("Eltern Müller");
    assertThat(afterwards.familie().email()).isNotEqualTo("eltern@example.com");
    assertThat(afterwards.notiz()).isEmpty();
    assertThat(afterwards.status()).isEqualTo(BuchungStatus.STORNIERT);
    assertThat(afterwards.anonymisiertAm()).isPresent();
  }

  @Test
  void angabenEntfernen_zusageThatHoldsAtVeroeffentlichterSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);

    // Am Presenter vorbei: Die Auswertungs-Route ist per URL in jedem Status erreichbar.
    assertThatThrownBy(() -> angabenEntfernen.angabenEntfernen(buchung))
        .isInstanceOf(BuchungStillActiveException.class);

    assertThat(loaded(termin).familie().elternName()).isEqualTo("Eltern Müller");
  }

  @Test
  void angabenEntfernen_zusageThatHoldsAfterTheSprechtag_leavesTheTerminVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);
    abschliessen(f.sprechtag().id().value());

    angabenEntfernen.angabenEntfernen(buchung);

    Termin reloaded = termine.load(termin.id()).orElseThrow();
    assertThat(reloaded.isBuchbar()).isFalse();
    Buchung afterwards = reloaded.activeBuchung().orElseThrow();
    assertThat(afterwards.familie().elternName()).isNotEqualTo("Eltern Müller");
    assertThat(afterwards.anonymisiertAm()).isPresent();
  }

  @Test
  void angabenEntfernen_secondTime_isNoErrorAndKeepsTheFirstTimestamp() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    UUID buchung = buchen(f.lehrauftrag(), termin);
    abschliessen(f.sprechtag().id().value());
    angabenEntfernen.angabenEntfernen(buchung);
    LocalDateTime first = loaded(termin).anonymisiertAm().orElseThrow();

    angabenEntfernen.angabenEntfernen(buchung);

    assertThat(loaded(termin).anonymisiertAm()).contains(first);
  }

  /**
   * Variante 2 aus #129: Stornierte Buchungen bleiben für die Auswertung erreichbar — gesondert, damit
   * Zähler und Terminplan weiter nur die geltenden Zusagen zeigen.
   */
  @Test
  void auswertung_listsStornierteSeparatelyAndCarriesTheNote() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    UUID storniert = buchen(f.lehrauftrag(), slots.get(0));
    UUID active = buchen(f.lehrauftrag(), slots.get(1));
    stornieren.stornieren(storniert, true);

    LehrkraftPlan plan =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow().plans().get(0);

    assertThat(plan.count()).isEqualTo(1);
    assertThat(plan.rows()).singleElement().satisfies(row -> {
      assertThat(row.buchungId()).isEqualTo(active);
      assertThat(row.storniert()).isFalse();
      assertThat(row.anonymisiertAm()).isNull();
    });
    assertThat(plan.stornierte()).singleElement().satisfies(row -> {
      assertThat(row.buchungId()).isEqualTo(storniert);
      assertThat(row.storniert()).isTrue();
      assertThat(row.anonymisiertAm()).isEqualTo(LocalDate.now());
    });
  }

  @Test
  void angabenEntfernen_unknownBuchung_isRejected() {
    veroeffentlichterSprechtag();

    assertThatThrownBy(() -> angabenEntfernen.angabenEntfernen(UUID.randomUUID()))
        .isInstanceOf(BuchungNotFoundException.class);
  }
}
