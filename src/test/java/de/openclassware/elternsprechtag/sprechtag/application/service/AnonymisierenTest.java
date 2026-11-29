package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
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
 * Der tägliche Anonymisierungs-Lauf (Issue #126) gegen eine echte Datenbank, mit der Standardfrist
 * von 30 Tagen: Kandidaten kommen aus den Query-Ports, verbindlich geprüft und geändert wird an
 * jedem Aggregat. Die Grenzfälle der Frist stehen ohne Spring in {@code SprechtagTest}, die der
 * Ersatzwerte in {@code TerminTest}.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
// Eine Adresse abseits des Defaults: So ist belegt, dass sie aus der Konfiguration kommt.
@TestPropertySource(properties = "elternsprechtag.anonymisierung-email=" + AnonymisierenTest.EMAIL)
class AnonymisierenTest extends AbstractServiceTest {

  static final String EMAIL = "anonym@schule.example";

  @Autowired private Anonymisieren anonymisieren;

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  /** Ein veröffentlichter Sprechtag am gewünschten Datum mit materialisierten Slots. */
  private Fixture veroeffentlichterSprechtag(LocalDate datum) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            datum,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  /** Über den Organizer-Nachtrag: Er bleibt offen bis zum Abschluss, auch nach dem Datum. */
  private void buche(UUID lehrauftrag, Termin termin, String name) {
    nachtragen.nachtragen(
        new NachtragenRequest(
            "Eltern " + name,
            "Kind " + name,
            name + "@example.com",
            List.of(new NachtragenWunsch(lehrauftrag, termin.id().value(), "Anliegen " + name))));
  }

  @Test
  void anonymisiere_nachAblauf_ersetztAlleBuchungenUndVermerktDenSprechtag() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    buche(f.lehrauftrag(), alleTermine().get(1), "schmidt");
    storniere(buchung -> buchung.familie().elternName().equals("Eltern schmidt"));
    schliesseAb(f.sprechtag().id().value());

    int anzahl = anonymisieren.anonymisieren();

    assertThat(anzahl).isEqualTo(1);
    List<Buchung> buchungen = alleBuchungen();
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
    Sprechtag danach = ladeSprechtag(f.sprechtag().id().value());
    assertThat(danach.anonymisiertAm()).isPresent();
    // Issue #129: Der Lauf vermerkt auch an jeder Buchung — die Auswertung bietet dort kein
    // „Angaben entfernen" mehr an.
    assertThat(buchungen).allSatisfy(buchung -> assertThat(buchung.anonymisiertAm()).isPresent());
    assertThat(danach.status()).isEqualTo(SprechtagStatus.ABGESCHLOSSEN);
  }

  /** Die Frist gilt auch für den abgesagten Sprechtag — seine Buchungen sind genauso personenbezogen. */
  @Test
  void anonymisiere_auchDenAbgesagtenSprechtag() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    absagen.absagen(f.sprechtag().id().value());

    int anzahl = anonymisieren.anonymisieren();

    assertThat(anzahl).isEqualTo(1);
    assertThat(alleBuchungen())
        .singleElement()
        .satisfies(b -> assertThat(b.familie().email()).isEqualTo(EMAIL));
    assertThat(ladeSprechtag(f.sprechtag().id().value()).anonymisiertAm()).isPresent();
  }

  /**
   * Ein Lauf, der nach den Terminen, aber vor dem Vermerk abbricht, lässt den Sprechtag fällig — der
   * nächste wiederholt ihn und überschreibt die Pseudonyme nur ein weiteres Mal.
   */
  @Test
  void anonymisiere_nachAbbruchVorDemVermerk_wiederholtDerNaechsteLaufDenSprechtag() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    schliesseAb(f.sprechtag().id().value());
    anonymisieren.anonymisieren();
    // Der Abbruch zwischen letztem Termin und Vermerk, nachgestellt: Termine anonymisiert, kein
    // Vermerk. Der Stand ist anders nicht herzustellen, ohne einen Fehler einzuschleusen.
    jdbc.update("update sprechtage set anonymisiert_am = null");

    int anzahl = anonymisieren.anonymisieren();

    assertThat(anzahl).isEqualTo(1);
    assertThat(alleBuchungen())
        .singleElement()
        .satisfies(b -> assertThat(b.familie().elternName()).matches("Eltern-[0-9a-f]{8}-001"));
    assertThat(ladeSprechtag(f.sprechtag().id().value()).anonymisiertAm()).isPresent();
  }

  /** Solange die Frist läuft, trägt die Auswertung keinen Vermerk — sie soll keinen Hinweis zeigen. */
  @Test
  void werteAus_vorAblaufDerFrist_ohneAnonymisierungsdatum() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(29));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    schliesseAb(f.sprechtag().id().value());
    anonymisieren.anonymisieren();

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.anonymisiertAm()).isNull();
    assertThat(auswertung.plans().get(0).rows())
        .singleElement()
        .satisfies(zeile -> assertThat(zeile.elternName()).isEqualTo("Eltern mueller"));
  }

  /**
   * Nach dem Lauf erklärt das Datum, was die Auswertung zeigt (Issue #127): Pseudonyme statt Namen,
   * leere Notizen — Zähler und Zeilen je Lehrkraft bleiben, denn aus ihnen wird der nächste
   * Sprechtag geplant.
   */
  @Test
  void werteAus_nachDemLauf_traegtDasDatumDesLaufsUndDieUnveraenderteAuslastung() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    buche(f.lehrauftrag(), alleTermine().get(2), "schmidt");
    entfallenLassen.recordAusfall(List.of(alleTermine().get(3).id().value()));
    schliesseAb(f.sprechtag().id().value());
    UUID sprechtagId = f.sprechtag().id().value();
    SprechtagAuswertung vorher = auswerten.viewAuswertung(sprechtagId).orElseThrow();
    assertThat(vorher.plans().get(0).entfallenCount()).isEqualTo(1);

    anonymisieren.anonymisieren();

    SprechtagAuswertung nachher = auswerten.viewAuswertung(sprechtagId).orElseThrow();
    LocalDate tagDesLaufs = ladeSprechtag(sprechtagId).anonymisiertAm().orElseThrow().toLocalDate();
    assertThat(nachher.anonymisiertAm()).isEqualTo(tagDesLaufs);
    assertThat(nachher.plans())
        .extracting(
            LehrkraftPlan::lehrkraftId,
            LehrkraftPlan::count,
            LehrkraftPlan::entfallenCount,
            p -> p.rows().size())
        .containsExactlyElementsOf(
            vorher.plans().stream()
                .map(p -> tuple(p.lehrkraftId(), p.count(), p.entfallenCount(), p.rows().size()))
                .toList());
    assertThat(nachher.plans().get(0).rows())
        .extracting(BuchungRow::startTime, BuchungRow::klasse, BuchungRow::fach)
        .containsExactly(
            tuple(LocalTime.of(14, 0), "5a", "Deutsch"), tuple(LocalTime.of(14, 30), "5a", "Deutsch"));
    assertThat(nachher.plans().get(0).rows())
        .allSatisfy(
            zeile -> {
              assertThat(zeile.elternName()).matches("Eltern-[0-9a-f]{8}-00[12]");
              assertThat(zeile.schuelerName()).matches("Schueler-[0-9a-f]{8}-00[12]");
              assertThat(zeile.notiz()).isNullOrEmpty();
            });
  }

  @Test
  void anonymisiere_zweiterLauf_laesstDenErledigtenSprechtagStehen() {
    Fixture f = veroeffentlichterSprechtag(LocalDate.now().minusDays(31));
    buche(f.lehrauftrag(), alleTermine().get(0), "mueller");
    schliesseAb(f.sprechtag().id().value());
    anonymisieren.anonymisieren();
    String pseudonym = alleBuchungen().get(0).familie().elternName();

    int anzahl = anonymisieren.anonymisieren();

    assertThat(anzahl).isZero();
    assertThat(alleBuchungen().get(0).familie().elternName()).isEqualTo(pseudonym);
  }
}
