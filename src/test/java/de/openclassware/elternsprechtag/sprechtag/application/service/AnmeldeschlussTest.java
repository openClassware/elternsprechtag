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

  private static final LocalDate TOMORROW = LocalDate.now().plusDays(1);
  private static final String SCHULKONTAKT = "Frau Weber\nTel. 0123 456789";

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  /** Ein Sprechtag morgen, als Entwurf mit der gegebenen Frist gespeichert, aber noch ohne Termine. */
  private Fixture entwurf(int anmeldefristDays) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", TOMORROW, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    Sprechtag loaded = loadSprechtag(sprechtag.id().value());
    loaded.changeAnmeldefrist(Anmeldefrist.ofDays(anmeldefristDays));
    sprechtage.save(loaded);
    return new Fixture(loaded, lehrauftrag);
  }

  private Fixture veroeffentlicht(int anmeldefristDays) {
    Fixture f = entwurf(anmeldefristDays);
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
  void buchen_beforeAnmeldeschluss_succeeds() {
    Fixture f = veroeffentlicht(1);

    assertThat(buchen.buchen(buchung(f.lehrauftrag(), allTermine().get(0)))).isEqualTo(1);
  }

  @Test
  void buchen_afterAnmeldeschluss_isRejectedWithoutBuchungAndWithoutDomainEvent() {
    Fixture f = veroeffentlicht(2);
    Termin termin = allTermine().get(0);

    assertThatThrownBy(() -> buchen.buchen(buchung(f.lehrauftrag(), termin)))
        .isInstanceOf(ElternBuchungClosedException.class);

    assertThat(allBuchungen()).isEmpty();
    assertThat(events.stream(BuchungenConfirmed.class)).isEmpty();
  }

  /** Die Seite war noch offen, als der Sprechtag abgesagt wurde. */
  @Test
  void buchen_atAnAbgesagterSprechtag_isRejected() {
    Fixture f = veroeffentlicht(1);
    Termin termin = allTermine().get(0);
    absagen.absagen(f.sprechtag().id().value());

    assertThatThrownBy(() -> buchen.buchen(buchung(f.lehrauftrag(), termin)))
        .isInstanceOf(ElternBuchungClosedException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  private PublicSprechtag open(Fixture f) {
    return openZugangsLink.open(f.sprechtag().accessToken().value()).orElseThrow();
  }

  private Zugangsstand zugangsstand(Fixture f) {
    return open(f).zugangsstand();
  }

  @Test
  void open_beforeAnmeldeschluss_isBuchbar() {
    assertThat(zugangsstand(veroeffentlicht(1))).isEqualTo(Zugangsstand.BUCHBAR);
  }

  /** Issue #177 — die Buchungsseite nennt den Anmeldeschluss, ab einem Tag als ganzen Tag. */
  @Test
  void open_namesTheLastBuchungDay() {
    PublicSprechtag opened = open(veroeffentlicht(1));

    assertThat(opened.lastBuchungDay()).isEqualTo(TOMORROW.minusDays(1));
    assertThat(opened.anmeldungUntilStart()).isFalse();
  }

  /** Issue #177 — bei Frist 0 schließt die Anmeldung mit dem Beginn, nicht um Mitternacht. */
  @Test
  void open_withAnmeldefristZero_namesTheSprechtagUntilItsStart() {
    PublicSprechtag opened = open(veroeffentlicht(0));

    assertThat(opened.lastBuchungDay()).isEqualTo(TOMORROW);
    assertThat(opened.anmeldungUntilStart()).isTrue();
  }

  /** Issue #123 — die Seite „Anmeldung beendet" nennt den Kontakt, den der Organizer gepflegt hat. */
  @Test
  void open_afterAnmeldeschluss_isBeendetWithTheMaintainedSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    maintainSchulkontakt(f);

    PublicSprechtag opened = open(f);

    assertThat(opened.zugangsstand()).isEqualTo(Zugangsstand.ANMELDUNG_BEENDET);
    assertThat(opened.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  /** Issue #131 — auch die Absage nennt den Weg zur Schule. */
  @Test
  void open_ofAnAbgesagter_isAbgesagtEvenAfterAnmeldeschlussWithTheMaintainedSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    maintainSchulkontakt(f);
    absagen.absagen(f.sprechtag().id().value());

    PublicSprechtag opened = open(f);

    assertThat(opened.zugangsstand()).isEqualTo(Zugangsstand.ABGESAGT);
    assertThat(opened.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  private void maintainSchulkontakt(Fixture f) {
    UUID id = f.sprechtag().id().value();
    SprechtagForm loaded = editSprechtag.loadForm(id).orElseThrow();
    loaded.setSchulkontakt(SCHULKONTAKT);
    editSprechtag.edit(id, loaded);
  }

  @Test
  void open_ofAnEntwurf_isNichtVerfuegbar() {
    assertThat(zugangsstand(entwurf(2))).isEqualTo(Zugangsstand.NICHT_VERFUEGBAR);
  }

  /** Issue #131 — „vorbei" folgt dem Abschluss, nicht der Uhr; der Kontakt bleibt die Aussage. */
  @Test
  void open_ofAnAbgeschlossener_isVorbeiWithTheMaintainedSchulkontakt() {
    Fixture f = veroeffentlicht(2);
    maintainSchulkontakt(f);
    abschliessen(f.sprechtag().id().value());

    PublicSprechtag opened = open(f);

    assertThat(opened.zugangsstand()).isEqualTo(Zugangsstand.VORBEI);
    assertThat(opened.schulkontakt()).isEqualTo(SCHULKONTAKT);
  }

  // --- Organizer-Strecke -------------------------------------------------------------------

  /** Die Frist schließt nur den Elternlink — Anrufe am Tag selbst nimmt der Organizer an. */
  @Test
  void nachtragen_afterAnmeldeschluss_succeeds() {
    Fixture f = veroeffentlicht(2);
    Termin termin = allTermine().get(0);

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
  void veroeffentlichen_withAnmeldefristExpired_succeedsAndReportsIt() {
    Fixture f = entwurf(2);

    Veroeffentlichen.Result result =
        veroeffentlichen.veroeffentlichen(f.sprechtag().id().value());

    assertThat(result.anmeldungAlreadyBeendet()).isTrue();
    assertThat(loadSprechtag(f.sprechtag().id().value()).status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  @Test
  void veroeffentlichen_withAnmeldefristOpen_reportsNothing() {
    Fixture f = entwurf(1);

    assertThat(
            veroeffentlichen.veroeffentlichen(f.sprechtag().id().value()).anmeldungAlreadyBeendet())
        .isFalse();
  }

  // --- Formular: hin und zurück ------------------------------------------------------------

  private SprechtagForm form(Integer anmeldefristDays) {
    SprechtagForm form = new SprechtagForm();
    form.setTitle("Frühling");
    form.setDate(TOMORROW);
    form.setStart(LocalTime.of(14, 0));
    form.setEnd(LocalTime.of(15, 0));
    form.setSlotInMinutes(15);
    form.setSchulkontakt(SCHULKONTAKT);
    form.setKlasseIds(java.util.Set.of(persistKlasse("5a")));
    form.setAnmeldefristDays(anmeldefristDays);
    return form;
  }

  @Test
  void newFormSuggestsTheDayBefore() {
    assertThat(new SprechtagForm().getAnmeldefristDays()).isEqualTo(1);
  }

  @Test
  void create_savesTheAnmeldefristAndTheFormReturnsIt() {
    UUID id = createSprechtag.create(form(4));

    assertThat(loadSprechtag(id).anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(4));
    assertThat(editSprechtag.loadForm(id).orElseThrow().getAnmeldefristDays()).isEqualTo(4);
  }

  @Test
  void edit_changesTheAnmeldefristAfterVeroeffentlichenToo() {
    Fixture f = veroeffentlicht(2);
    UUID id = f.sprechtag().id().value();
    SprechtagForm loaded = editSprechtag.loadForm(id).orElseThrow();
    loaded.setAnmeldefristDays(0);

    editSprechtag.edit(id, loaded);

    assertThat(loadSprechtag(id).anmeldefrist()).isEqualTo(Anmeldefrist.ofDays(0));
    assertThat(zugangsstand(f))
        .as("die abgelaufene Frist ist wieder offen")
        .isEqualTo(Zugangsstand.BUCHBAR);
  }

  @Test
  void duplicate_takesOverTheAnmeldefrist() {
    UUID original = createSprechtag.create(form(4));

    UUID copy = duplicateSprechtag.duplicate(original);

    assertThat(editSprechtag.loadForm(copy).orElseThrow().getAnmeldefristDays()).isEqualTo(4);
  }
}
