package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsAnfrage;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Klassenauswahl;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagFormular;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Sprechtagsuebersicht.SprechtagZeile;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Sprechtagszugang.OeffentlicherSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Sprechtagszugang.Zugangsstand;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagAbgesagt;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHatBuchungenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNichtLoeschbarException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagVeroeffentlicht;
import de.openclassware.elternsprechtag.sprechtag.domain.StatusuebergangException;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.ZeitstrukturEingefrorenException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Die Sprechtag-Use-Cases gegen eine echte Datenbank — Nachfolger des alten
 * {@code SprechtagServiceTest}.
 *
 * <p>Was hier steht, braucht die Datenbank oder die Naht zwischen zwei Aggregaten: Materialisierung,
 * Read-Modelle, Ereignisse, das Verwerfen der Termine beim Zurücknehmen. Die Invarianten des
 * Sprechtags selbst stehen ohne Spring in {@code SprechtagTest} — dort, wo sie gelten.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
@RecordApplicationEvents
class SprechtagUseCaseTest extends AbstractServiceTest {

  @Autowired private ApplicationEvents events;

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATUM = LocalDate.of(2099, 7, 20);

  private SprechtagFormular formular(
      String titel, LocalTime beginn, LocalTime ende, int slot, UUID... klassen) {
    SprechtagFormular formular = new SprechtagFormular();
    formular.setTitel(titel);
    formular.setDatum(DATUM);
    formular.setBeginn(beginn);
    formular.setEnde(ende);
    formular.setSlotInMinuten(slot);
    formular.setSchulkontakt(SCHULKONTAKT);
    formular.setKlasseIds(
        Arrays.stream(klassen).collect(Collectors.toCollection(LinkedHashSet::new)));
    return formular;
  }

  /** Eine Klasse mit einer Lehrkraft — so entstehen beim Veröffentlichen überhaupt Termine. */
  private UUID klasseMitLehrkraft(String name) {
    UUID klasse = persistKlasse(name);
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID fach = persistFach("Deutsch", "D");
    persistLehrauftrag(lehrkraft, klasse, fach);
    return klasse;
  }

  // --- Anlegen und Bearbeiten ---------------------------------------------------------------

  @Test
  void anlegen_erzeugtEinenEntwurfOhneTermine() {
    UUID klasse = persistKlasse("5a");

    UUID id = anlegen.lege(formular("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    Sprechtag gespeichert = ladeSprechtag(id);
    assertThat(gespeichert.titel()).isEqualTo("Frühling");
    assertThat(gespeichert.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(gespeichert.klassen()).hasSize(1);
    assertThat(alleTermine()).as("Entwurf materialisiert keine Termine").isEmpty();
  }

  @Test
  void bearbeiten_behaeltIdUndStatus() {
    UUID klasse = persistKlasse("5a");
    UUID id = anlegen.lege(formular("Alt", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    bearbeiten.bearbeite(id, formular("Neu", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(ladeSprechtag(id).titel()).isEqualTo("Neu");
    assertThat(ladeSprechtag(id).status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(jdbc.queryForObject("select count(*) from sprechtage", Long.class)).isEqualTo(1);
  }

  /** #117 — auch ein Formular mit fremdem Token würfelt den verteilten Link nicht neu. */
  @Test
  void bearbeiten_behaeltDasZugangsToken() {
    UUID klasse = persistKlasse("5a");
    UUID id = anlegen.lege(formular("Alt", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    String token = bearbeiten.ladeFormular(id).orElseThrow().getAccessToken();

    SprechtagFormular geaendert =
        formular("Neu", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    geaendert.setAccessToken(UUID.randomUUID().toString());
    bearbeiten.bearbeite(id, geaendert);

    assertThat(token).isNotBlank();
    assertThat(ladeSprechtag(id).accessToken().wert()).isEqualTo(token);
  }

  @Test
  void formularTraegtDenSchulkontaktUndDieKlassen() {
    UUID a = persistKlasse("5a");
    UUID b = persistKlasse("7a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, a, b);

    SprechtagFormular geladen = bearbeiten.ladeFormular(sprechtag.id().wert()).orElseThrow();

    assertThat(geladen.getTitel()).isEqualTo("Frühling");
    assertThat(geladen.getSchulkontakt()).isEqualTo(SCHULKONTAKT);
    assertThat(geladen.getKlasseIds()).containsExactlyInAnyOrder(a, b);
    assertThat(geladen.isZeitstrukturEingefroren()).as("ein Entwurf ist noch offen").isFalse();
  }

  /**
   * `ABDECKUNG.md` Z. 87 verlangt „gesperrt", nicht „abgewiesen": Das Formular sagt der Oberfläche,
   * dass sie diese Felder gar nicht erst zur Eingabe anbieten soll.
   */
  @Test
  void formularEinesVeroeffentlichten_meldetDieEingefroreneZeitstruktur() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, persistKlasse("5a"));

    assertThat(bearbeiten.ladeFormular(sprechtag.id().wert()).orElseThrow().isZeitstrukturEingefroren())
        .isTrue();
  }

  @Test
  void anlegen_ohneSchulkontakt_wirdNichtGespeichert() {
    UUID klasse = persistKlasse("5a");
    SprechtagFormular formular =
        formular("Entwurf", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    formular.setSchulkontakt("   \n  ");

    assertThatThrownBy(() -> anlegen.lege(formular)).isInstanceOf(IllegalArgumentException.class);

    assertThat(jdbc.queryForObject("select count(*) from sprechtage", Long.class))
        .as("nichts angelegt")
        .isZero();
  }

  @Test
  void anlegen_ohneSlotdauer_wirdNichtGespeichert() {
    UUID klasse = persistKlasse("5a");
    SprechtagFormular formular =
        formular("Entwurf", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    formular.setSlotInMinuten(null);

    assertThatThrownBy(() -> anlegen.lege(formular)).isInstanceOf(IllegalArgumentException.class);
  }

  /** `ABDECKUNG.md` Z. 87 — die Sperre gilt auch über den Formularweg, nicht nur am Aggregat. */
  @Test
  void bearbeiten_zeitfensterEinesVeroeffentlichten_wirdAbgelehnt() {
    UUID klasse = klasseMitLehrkraft("5a");
    UUID id = anlegen.lege(formular("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    veroeffentlichen.veroeffentliche(id);

    assertThatThrownBy(
            () ->
                bearbeiten.bearbeite(
                    id, formular("Frühling", LocalTime.of(16, 0), LocalTime.of(18, 0), 15, klasse)))
        .isInstanceOf(ZeitstrukturEingefrorenException.class);

    assertThat(ladeSprechtag(id).zeitfenster().beginn()).isEqualTo(LocalTime.of(14, 0));
  }

  /** `ABDECKUNG.md` Z. 90 — Titel und Ort bleiben auch danach änderbar. */
  @Test
  void bearbeiten_titelEinesVeroeffentlichten_bleibtErlaubt() {
    UUID klasse = klasseMitLehrkraft("5a");
    UUID id = anlegen.lege(formular("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    veroeffentlichen.veroeffentliche(id);

    bearbeiten.bearbeite(
        id, formular("Frühling (Raumänderung)", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(ladeSprechtag(id).titel()).isEqualTo("Frühling (Raumänderung)");
  }

  /** `ABDECKUNG.md` Z. 93 — ein abgesagter Sprechtag lässt sich nicht über „Speichern" wiederbeleben. */
  @Test
  void bearbeiten_einesAbgesagten_wirdAbgelehnt() {
    UUID klasse = persistKlasse("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ABGESAGT, klasse);

    assertThatThrownBy(
            () ->
                bearbeiten.bearbeite(
                    sprechtag.id().wert(),
                    formular("Doch wieder da", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse)))
        .isInstanceOf(StatusuebergangException.class);

    assertThat(ladeSprechtag(sprechtag.id().wert()).status()).isEqualTo(SprechtagStatus.ABGESAGT);
  }

  // --- Veröffentlichen und Materialisieren ---------------------------------------------------

  @Test
  void veroeffentlichen_erzeugtJeLehrkraftUndSlotEinenTermin() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);

    // 14:00–15:00 in 15-Minuten-Slots => 4 Slots, eine Lehrkraft => 4 Termine.
    assertThat(veroeffentlichen.veroeffentliche(sprechtag.id().wert()).erzeugteTermine()).isEqualTo(4);
    assertThat(alleTermine()).hasSize(4).allSatisfy(t -> assertThat(t.istBuchbar()).isTrue());
    assertThat(events.stream(SprechtagVeroeffentlicht.class))
        .extracting(SprechtagVeroeffentlicht::sprechtag)
        .containsExactly(sprechtag.id());
  }

  @Test
  void veroeffentlichen_verwirftDenAngebrochenenRestSlot() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Kurz", DATUM, LocalTime.of(14, 0), LocalTime.of(14, 50), 20,
            SprechtagStatus.ENTWURF, klasse);

    // 14:00 und 14:20 passen; 14:40 + 20 = 15:00 liegt hinter 14:50.
    assertThat(veroeffentlichen.veroeffentliche(sprechtag.id().wert()).erzeugteTermine()).isEqualTo(2);
  }

  /** `ABDECKUNG.md` Z. 94 — keine der gewählten Klassen hat einen Lehrauftrag. */
  @Test
  void veroeffentlichen_ohneLehrauftrag_meldetKeineTermine() {
    UUID klasse = persistKlasse("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);

    assertThat(veroeffentlichen.veroeffentliche(sprechtag.id().wert()).ohneTermine()).isTrue();
    assertThat(ladeSprechtag(sprechtag.id().wert()).status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  @Test
  void materialisieren_istIdempotent() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentliche(sprechtag.id().wert());

    // Erneutes Speichern eines bereits veröffentlichten Sprechtags erzeugt keine neuen Termine.
    bearbeiten.bearbeite(
        sprechtag.id().wert(),
        formular("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(alleTermine()).hasSize(4);
  }

  // --- Absagen und Abschließen ---------------------------------------------------------------

  @Test
  void absagen_meldetDasEreignis() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, persistKlasse("5a"));

    absagen.sageAb(sprechtag.id().wert());

    assertThat(events.stream(SprechtagAbgesagt.class))
        .extracting(SprechtagAbgesagt::sprechtag)
        .containsExactly(sprechtag.id());
  }

  // --- Zurück auf Entwurf ---------------------------------------------------------------------

  /** `ABDECKUNG.md` Z. 91 — zu früh veröffentlicht, noch keine Buchung: erlaubt. */
  @Test
  void zurueckAufEntwurf_ohneBuchung_verwirftDieTermine() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentliche(sprechtag.id().wert());

    zurueckAufEntwurf.nimmZurueck(sprechtag.id().wert());

    assertThat(ladeSprechtag(sprechtag.id().wert()).status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(alleTermine()).as("die Termine haben ihre Grundlage verloren").isEmpty();
  }

  @Test
  void zurueckAufEntwurf_machtDieZeitstrukturWiederAenderbar() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().wert();
    veroeffentlichen.veroeffentliche(id);
    zurueckAufEntwurf.nimmZurueck(id);

    bearbeiten.bearbeite(id, formular("Frühling", LocalTime.of(16, 0), LocalTime.of(17, 0), 30, klasse));
    veroeffentlichen.veroeffentliche(id);

    // Neue Zeitstruktur, neu gerechnet: 16:00–17:00 in 30-Minuten-Slots => 2 Termine.
    assertThat(alleTermine()).hasSize(2);
  }

  /** `ABDECKUNG.md` Z. 92 — zurück auf Entwurf, obwohl gebucht wurde: verhindert. */
  @Test
  void zurueckAufEntwurf_nachEinerBuchung_verweistAufDieAbsage() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().wert();
    veroeffentlichen.veroeffentliche(id);
    bucheErstenTermin();

    assertThatThrownBy(() -> zurueckAufEntwurf.nimmZurueck(id))
        .isInstanceOf(SprechtagHatBuchungenException.class);

    assertThat(ladeSprechtag(id).status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(alleTermine()).as("nichts verworfen").hasSize(4);
  }

  /** Auch eine stornierte Buchung zählt: Benachrichtigt wurde trotzdem. */
  @Test
  void zurueckAufEntwurf_nachEinerStornierung_bleibtVerhindert() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().wert();
    veroeffentlichen.veroeffentliche(id);
    bucheErstenTermin();
    storniere(buchung -> true);

    assertThatThrownBy(() -> zurueckAufEntwurf.nimmZurueck(id))
        .isInstanceOf(SprechtagHatBuchungenException.class);
  }

  // --- Löschen (#132) -------------------------------------------------------------------------

  @Test
  void loeschen_entferntDenEntwurf() {
    UUID klasse = persistKlasse("5a");
    UUID id = anlegen.lege(formular("Fehlgriff", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    loeschen.loesche(id);

    assertThat(sprechtage.lade(SprechtagId.von(id))).isEmpty();
    assertThat(sprechtagsuebersicht.alle()).isEmpty();
  }

  /** Der Rückweg zum Entwurf hat die Termine schon verworfen — nichts hält das Löschen auf. */
  @Test
  void loeschen_einesZurueckgenommenenEntwurfs_gelingt() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().wert();
    veroeffentlichen.veroeffentliche(id);
    zurueckAufEntwurf.nimmZurueck(id);

    loeschen.loesche(id);

    assertThat(sprechtage.lade(sprechtag.id())).isEmpty();
  }

  /** Ein veröffentlichter Sprechtag wird abgesagt, nicht gelöscht — Termine und Status bleiben. */
  @Test
  void loeschen_einesVeroeffentlichten_wirdAbgewiesen() {
    UUID klasse = klasseMitLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().wert();
    veroeffentlichen.veroeffentliche(id);

    assertThatThrownBy(() -> loeschen.loesche(id))
        .isInstanceOf(SprechtagNichtLoeschbarException.class);

    assertThat(ladeSprechtag(id).status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(alleTermine()).as("nichts verworfen").hasSize(4);
  }

  /** Doppelklick oder zweiter Tab: Was schon weg ist, ist kein Fehler. */
  @Test
  void loeschen_einesUnbekanntenSprechtags_istKeinFehler() {
    UUID klasse = persistKlasse("5a");
    UUID id = anlegen.lege(formular("Fehlgriff", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    loeschen.loesche(id);

    loeschen.loesche(id);

    assertThat(sprechtage.lade(SprechtagId.von(id))).isEmpty();
  }

  // --- Duplizieren und Read-Modelle -----------------------------------------------------------

  @Test
  void duplizieren_erzeugtEinenEntwurfMitEigenemToken() {
    UUID klasse = persistKlasse("5a");
    Sprechtag original =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, klasse);

    Sprechtag kopie = ladeSprechtag(duplizieren.dupliziere(original.id().wert()));

    assertThat(kopie.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(kopie.accessToken()).isNotEqualTo(original.accessToken());
    assertThat(kopie.schulkontakt()).isEqualTo(original.schulkontakt());
    assertThat(kopie.klassen()).isEqualTo(original.klassen());
  }

  @Test
  void uebersicht_istNachDatumSortiertUndTraegtDieKlassennamen() {
    UUID klasse = persistKlasse("5a");
    persistSprechtag(
        "Später", LocalDate.of(2026, 9, 1), LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
        SprechtagStatus.ENTWURF, klasse);
    persistSprechtag(
        "Früher", LocalDate.of(2026, 3, 1), LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
        SprechtagStatus.ENTWURF, klasse);

    List<SprechtagZeile> zeilen = sprechtagsuebersicht.alle();

    assertThat(zeilen).extracting(SprechtagZeile::titel).containsExactly("Früher", "Später");
    assertThat(zeilen.get(0).klassen()).containsExactly("5a");
  }

  @Test
  void zugang_ueberDasTokenLiefertDieWaehlbarenKlassen() {
    UUID a = persistKlasse("5a");
    UUID b = persistKlasse("7a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, a, b);

    OeffentlicherSprechtag geoeffnet =
        sprechtagszugang.oeffne(sprechtag.accessToken().wert()).orElseThrow();

    assertThat(geoeffnet.stand()).isEqualTo(Zugangsstand.BUCHBAR);
    assertThat(geoeffnet.klassen()).extracting("name").containsExactly("5a", "7a");
  }

  @Test
  void zugang_einesAbgesagtenIstNichtBuchbar() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ABGESAGT, persistKlasse("5a"));

    OeffentlicherSprechtag geoeffnet =
        sprechtagszugang.oeffne(sprechtag.accessToken().wert()).orElseThrow();

    assertThat(geoeffnet.stand()).isEqualTo(Zugangsstand.ABGESAGT);
  }

  @Test
  void zugang_mitUnbekanntemToken_liefertNichts() {
    assertThat(sprechtagszugang.oeffne(UUID.randomUUID().toString())).isEmpty();
    assertThat(sprechtagszugang.oeffne("  ")).isEmpty();
  }

  // --- Betroffene vor der Absage ----------------------------------------------------------------

  /**
   * Die Zahl im Bestätigungsdialog muss dieselbe Menge meinen wie der spätere Versand: aktive
   * Buchungen, je Adresse und Kind einmal (ADR 0007). Zwei Termine desselben Kindes sind eine Mail
   * und damit ein Betroffener; eine stornierte Buchung ist keiner.
   */
  @Test
  void betroffeneKinder_werdenJeAdresseUndKindEinmalGezaehlt_ohneStornierte() {
    UUID sprechtag = veroeffentlichterSprechtagMitVierSlots();
    List<Termin> slots = alleTermine();
    UUID lehrauftrag = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buche(lehrauftrag, slots.get(0), "a@example.com");
    buche(lehrauftrag, slots.get(1), "a@example.com");
    buche(lehrauftrag, slots.get(2), "b@example.com");
    storniere(buchung -> buchung.familie().email().equals("b@example.com"));

    assertThat(absagen.zaehleBetroffeneKinder(sprechtag)).isEqualTo(1);
  }

  /** Geschwister — oder Familien an der Stellvertreteradresse — bekommen je eine eigene Absage. */
  @Test
  void betroffeneKinder_anEinerAdresse_zaehlenJeKind() {
    UUID sprechtag = veroeffentlichterSprechtagMitVierSlots();
    List<Termin> slots = alleTermine();
    UUID lehrauftrag = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buche(lehrauftrag, slots.get(0), "Lena Müller", "sekretariat@schule.example");
    buche(lehrauftrag, slots.get(1), "Ben Yilmaz", "sekretariat@schule.example");

    assertThat(absagen.zaehleBetroffeneKinder(sprechtag)).isEqualTo(2);
  }

  @Test
  void betroffeneKinder_ohneAktiveBuchung_sindKeine() {
    assertThat(absagen.zaehleBetroffeneKinder(veroeffentlichterSprechtagMitVierSlots())).isZero();
  }

  // --- Hilfen ---------------------------------------------------------------------------------

  /** Ein veröffentlichter Sprechtag mit einer Lehrkraft — vier Slots à 15 Minuten. */
  private UUID veroeffentlichterSprechtagMitVierSlots() {
    UUID klasse = persistKlasse("5a");
    persistLehrauftrag(
        persistLehrkraft("Anna", "Berg", "BER"), klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATUM, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentliche(sprechtag.id().wert());
    return sprechtag.id().wert();
  }

  private void buche(UUID lehrauftrag, Termin termin, String email) {
    buche(lehrauftrag, termin, "Kind " + email, email);
  }

  private void buche(UUID lehrauftrag, Termin termin, String kind, String email) {
    buchen.buchen(
        new BuchungsAnfrage(
            "Eltern " + email,
            kind,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().wert(), null))));
  }

  private void bucheErstenTermin() {
    Termin termin = alleTermine().get(0);
    UUID lehrauftragId = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buchen.buchen(
        new BuchungsAnfrage(
            "Elke Elternteil",
            "Karl Kind",
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftragId, termin.id().wert(), null))));
  }

  // --- Klassenauswahl -----------------------------------------------------------------------

  @Test
  void klassenauswahl_beimAnlegen_bietetNurAktiveKlassen() {
    UUID aktiv = persistKlasse("5a");
    UUID stillgelegt = persistKlasse("7b");
    maintainStammdaten.klasseStilllegen(stillgelegt);

    assertThat(klassenauswahl.waehlbareKlassen(Set.of()))
        .extracting(Klassenauswahl.KlasseOption::id)
        .containsExactly(aktiv);
  }

  /**
   * Der Fall, der einem Entwurf sonst still eine Klasse nähme: Das Formular kann nur
   * zurückschreiben, was es anbietet. Wer nur den Titel ändert, darf die inzwischen stillgelegte
   * Klasse nicht dabei verlieren.
   */
  @Test
  void klassenauswahl_beimBearbeiten_behaeltDieBereitsGewaehlteStillgelegteKlasse() {
    UUID aktiv = persistKlasse("5a");
    UUID stillgelegt = persistKlasse("7b");
    maintainStammdaten.klasseStilllegen(stillgelegt);

    assertThat(klassenauswahl.waehlbareKlassen(Set.of(stillgelegt)))
        .extracting(Klassenauswahl.KlasseOption::id)
        .containsExactly(aktiv, stillgelegt);
  }
}
