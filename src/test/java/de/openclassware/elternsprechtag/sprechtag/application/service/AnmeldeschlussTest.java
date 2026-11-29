package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.PublicSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.Zugangsstand;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.ElternBuchungClosedException;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Die Anmeldefrist an den Use Cases (Issue #122) — nur, <em>dass</em> die Regel an der richtigen
 * Stelle greift. Die Regel selbst ({@code nimmtElternbuchungenAn}) steht ohne Spring in {@code
 * SprechtagTest}.
 *
 * <p>Ohne {@code Clock}: Die Daten stehen relativ zu {@link LocalDate#now()} — „Sprechtag morgen,
 * Frist 2 Tage" ist eine abgelaufene Frist, an jedem Tag, an dem der Test läuft.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
@RecordApplicationEvents
class AnmeldeschlussTest extends AbstractServiceTest {

  @Autowired private ApplicationEvents events;

  private static final LocalDate MORGEN = LocalDate.now().plusDays(1);
  private static final String SCHULKONTAKT = "Frau Weber\nTel. 0123 456789";

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  /** Ein Sprechtag morgen, als Entwurf mit der gegebenen Frist gespeichert, aber noch ohne Termine. */
  private Fixture entwurf(int fristTage) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", MORGEN, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    Sprechtag geladen = ladeSprechtag(sprechtag.id().value());
    geladen.changeAnmeldefrist(Anmeldefrist.ofDays(fristTage));
    sprechtage.save(geladen);
    return new Fixture(geladen, lehrauftrag);
  }

  private Fixture veroeffentlicht(int fristTage) {
    Fixture f = entwurf(fristTage);
    veroeffentlichen.veroeffentlichen(f.sprechtag().id().value());
    return f;
  }

  private static BuchungRequest buchung(UUID lehrauftrag, Termin termin) {
    return new BuchungRequest(
        "Eltern Müller",
        "Kind Müller",
        "mueller@example.com",
        List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null)));
  }

  // --- Elternlink: Buchen und Zugang -------------------------------------------------------

  @Test
  void buchen_vorDemAnmeldeschluss_gehtDurch() {
    Fixture f = veroeffentlicht(1);

    assertThat(buchen.buchen(buchung(f.lehrauftrag(), alleTermine().get(0)))).isEqualTo(1);
  }

  @Test
  void buchen_nachDemAnmeldeschluss_wirdAbgewiesenOhneBuchungUndOhneEreignis() {
    Fixture f = veroeffentlicht(2);
    Termin termin = alleTermine().get(0);

    assertThatThrownBy(() -> buchen.buchen(buchung(f.lehrauftrag(), termin)))
        .isInstanceOf(ElternBuchungClosedException.class);

    assertThat(alleBuchungen()).isEmpty();
    assertThat(events.stream(BuchungenConfirmed.class)).isEmpty();
  }

  /** Die Seite war noch offen, als der Sprechtag abgesagt wurde. */
  @Test
  void buchen_anEinemAbgesagtenSprechtag_wirdAbgewiesen() {
    Fixture f = veroeffentlicht(1);
    Termin termin = alleTermine().get(0);
    absagen.absagen(f.sprechtag().id().value());

    assertThatThrownBy(() -> buchen.buchen(buchung(f.lehrauftrag(), termin)))
        .isInstanceOf(ElternBuchungClosedException.class);

    assertThat(alleBuchungen()).isEmpty();
  }

  private PublicSprechtag oeffne(Fixture f) {
    return sprechtagszugang.open(f.sprechtag().accessToken().value()).orElseThrow();
  }

  private Zugangsstand stand(Fixture f) {
    return oeffne(f).zugangsstand();
  }

  @Test
  void zugang_vorDemAnmeldeschluss_istBuchbar() {
    assertThat(stand(veroeffentlicht(1))).isEqualTo(Zugangsstand.BUCHBAR);
  }

  /** Issue #177 — die Buchungsseite nennt den Anmeldeschluss, ab einem Tag als ganzen Tag. */
  @Test
  void zugang_nenntDenLetztenBuchungstag() {
    PublicSprechtag geoeffnet = oeffne(veroeffentlicht(1));

    assertThat(geoeffnet.lastBuchungDay()).isEqualTo(MORGEN.minusDays(1));
    assertThat(geoeffnet.anmeldungUntilStart()).isFalse();
  }

  /** Issue #177 — bei Frist 0 schließt die Anmeldung mit dem Beginn, nicht um Mitternacht. */
  @Test
  void zugang_beiFristNull_nenntDenSprechtagBisZumBeginn() {
    PublicSprechtag geoeffnet = oeffne(veroeffentlicht(0));

    assertThat(geoeffnet.lastBuchungDay()).isEqualTo(MORGEN);
    assertThat(geoeffnet.anmeldungUntilStart()).isTrue();
  }

  /** Issue #123 — die Seite „Anmeldung beendet" nennt den Kontakt, den der Organizer gepflegt hat. */
  @Test
  void zugang_nachDemAnmeldeschluss_istBeendetMitDemGepflegtenSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    pflegeSchulkontakt(f);

    PublicSprechtag geoeffnet = oeffne(f);

    assertThat(geoeffnet.zugangsstand()).isEqualTo(Zugangsstand.ANMELDUNG_BEENDET);
    assertThat(geoeffnet.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  /** Issue #131 — auch die Absage nennt den Weg zur Schule. */
  @Test
  void zugang_einesAbgesagten_istAbgesagtAuchNachDemAnmeldeschlussMitDemGepflegtenSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    pflegeSchulkontakt(f);
    absagen.absagen(f.sprechtag().id().value());

    PublicSprechtag geoeffnet = oeffne(f);

    assertThat(geoeffnet.zugangsstand()).isEqualTo(Zugangsstand.ABGESAGT);
    assertThat(geoeffnet.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  private void pflegeSchulkontakt(Fixture f) {
    UUID id = f.sprechtag().id().value();
    SprechtagForm geladen = bearbeiten.loadForm(id).orElseThrow();
    geladen.setSchulkontakt(SCHULKONTAKT);
    bearbeiten.edit(id, geladen);
  }

  @Test
  void zugang_einesEntwurfs_istNichtVerfuegbar() {
    assertThat(stand(entwurf(2))).isEqualTo(Zugangsstand.NICHT_VERFUEGBAR);
  }

  /** Issue #131 — „vorbei" folgt dem Abschluss, nicht der Uhr; der Kontakt bleibt die Aussage. */
  @Test
  void zugang_einesAbgeschlossenen_istVorbeiMitDemGepflegtenSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    pflegeSchulkontakt(f);
    schliesseAb(f.sprechtag().id().value());

    PublicSprechtag geoeffnet = oeffne(f);

    assertThat(geoeffnet.zugangsstand()).isEqualTo(Zugangsstand.VORBEI);
    assertThat(geoeffnet.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  // --- Organizer-Strecke -------------------------------------------------------------------

  /** Die Frist schließt nur den Elternlink — Anrufe am Tag selbst nimmt der Organizer an. */
  @Test
  void nachtragen_nachDemAnmeldeschluss_gehtDurch() {
    Fixture f = veroeffentlicht(2);
    Termin termin = alleTermine().get(0);

    int gebucht =
        nachtragen.nachtragen(
            new NachtragenRequest(
                "Eltern Müller",
                "Kind Müller",
                "mueller@example.com",
                List.of(new NachtragenWunsch(f.lehrauftrag(), termin.id().value(), null))));

    assertThat(gebucht).isEqualTo(1);
  }

  @Test
  void veroeffentlichen_mitAbgelaufenerFrist_veroeffentlichtUndMeldetEs() {
    Fixture f = entwurf(2);

    Veroeffentlichen.Result ergebnis =
        veroeffentlichen.veroeffentlichen(f.sprechtag().id().value());

    assertThat(ergebnis.anmeldungAlreadyBeendet()).isTrue();
    assertThat(ladeSprechtag(f.sprechtag().id().value()).status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  @Test
  void veroeffentlichen_mitOffenerFrist_meldetNichts() {
    Fixture f = entwurf(1);

    assertThat(
            veroeffentlichen.veroeffentlichen(f.sprechtag().id().value()).anmeldungAlreadyBeendet())
        .isFalse();
  }

  // --- Formular: hin und zurück ------------------------------------------------------------

  private SprechtagForm formular(Integer fristTage) {
    SprechtagForm formular = new SprechtagForm();
    formular.setTitle("Frühling");
    formular.setDate(MORGEN);
    formular.setStart(LocalTime.of(14, 0));
    formular.setEnd(LocalTime.of(15, 0));
    formular.setSlotInMinutes(15);
    formular.setSchulkontakt(SCHULKONTAKT);
    formular.setKlasseIds(java.util.Set.of(persistKlasse("5a")));
    formular.setAnmeldefristDays(fristTage);
    return formular;
  }

  @Test
  void einNeuesFormularSchlaegtDenVortagVor() {
    assertThat(new SprechtagForm().getAnmeldefristDays()).isEqualTo(1);
  }

  @Test
  void anlegen_speichertDieFristUndDasFormularLiefertSieZurueck() {
    UUID id = anlegen.create(formular(4));

    assertThat(ladeSprechtag(id).anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(4));
    assertThat(bearbeiten.loadForm(id).orElseThrow().getAnmeldefristDays()).isEqualTo(4);
  }

  @Test
  void bearbeiten_aendertDieFristAuchNachDemVeroeffentlichen() {
    Fixture f = veroeffentlicht(2);
    UUID id = f.sprechtag().id().value();
    SprechtagForm geladen = bearbeiten.loadForm(id).orElseThrow();
    geladen.setAnmeldefristDays(0);

    bearbeiten.edit(id, geladen);

    assertThat(ladeSprechtag(id).anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(0));
    assertThat(stand(f)).as("die abgelaufene Frist ist wieder offen").isEqualTo(Zugangsstand.BUCHBAR);
  }

  @Test
  void duplizieren_uebernimmtDieFrist() {
    UUID original = anlegen.create(formular(4));

    UUID kopie = duplizieren.duplicate(original);

    assertThat(bearbeiten.loadForm(kopie).orElseThrow().getAnmeldefristDays()).isEqualTo(4);
  }
}
