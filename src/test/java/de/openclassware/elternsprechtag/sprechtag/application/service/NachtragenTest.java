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
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Der Organizer-Nachtrag gegen eine echte Datenbank — Nachfolger-Gegenstück zu
 * {@link BuchenAndViewAuswertungTest}: fachlich derselbe Vorgang, nur über den eigenen Port {@code
 * Nachtragen} angestoßen. Die Kernregeln (alles-oder-nichts, Zeitkonflikt, Rollback) sind dort
 * bereits erschöpfend geprüft, weil sie aus der geteilten {@link BuchungsvorgangService} kommen;
 * hier steht nur, was den Nachtrag von ihm unterscheidet.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class NachtragenTest extends AbstractServiceTest {

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  private Fixture veroeffentlichterSprechtag() {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID fach = persistFach("Deutsch", "D");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, fach);
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, klasse, lehrauftrag, lehrkraft);
  }

  private NachtragenRequest request(UUID lehrauftrag, Termin... termine) {
    List<NachtragenWunsch> wuensche =
        Arrays.stream(termine)
            .map(t -> new NachtragenWunsch(lehrauftrag, t.id().value(), "Bitte pünktlich"))
            .toList();
    return new NachtragenRequest(
        "Eltern Müller", "Kind Müller", "eltern.mueller@example.com", wuensche);
  }

  @Test
  void nachtragen_happyPath_createsBuchungAndMakesTerminVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);

    int gebucht = nachtragen.nachtragen(request(f.lehrauftrag(), termin));

    assertThat(gebucht).isEqualTo(1);
    assertThat(allBuchungen()).hasSize(1);
    Buchung persisted = allBuchungen().get(0);
    assertThat(persisted.isActive()).isTrue();
    assertThat(persisted.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(termine.load(termin.id()).orElseThrow().isBuchbar()).isFalse();
  }

  @Test
  void nachtragen_multipleWuensche_allOrNothing() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();

    int gebucht = nachtragen.nachtragen(request(f.lehrauftrag(), buchbare.get(0), buchbare.get(1)));

    assertThat(gebucht).isEqualTo(2);
    assertThat(allBuchungen()).hasSize(2);
  }

  @Test
  void nachtragen_slotAlreadyVergeben_throwsAndPersistsNothing() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    nachtragen.nachtragen(request(f.lehrauftrag(), termin));

    Termin outdated = termine.load(termin.id()).orElseThrow();
    assertThatThrownBy(() -> nachtragen.nachtragen(request(f.lehrauftrag(), outdated)))
        .isInstanceOf(TerminVergebenException.class);
    assertThat(allBuchungen()).hasSize(1);
  }

  @Test
  void nachtragen_allOrNothing_rollsBackEarlierSlotWhenLaterSlotVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();
    Termin first = buchbare.get(0);
    Termin second = buchbare.get(1);
    // Zweiter Slot wird zwischenzeitlich vergeben — von einer anderen Familie.
    nachtragen.nachtragen(
        new NachtragenRequest(
            "Eltern Schmidt",
            "Kind Schmidt",
            "schmidt@example.com",
            List.of(new NachtragenWunsch(f.lehrauftrag(), second.id().value(), null))));

    assertThatThrownBy(() -> nachtragen.nachtragen(request(f.lehrauftrag(), first, second)))
        .isInstanceOf(TerminVergebenException.class);

    // Kronjuwel: der bereits verarbeitete erste Slot wurde zurückgerollt, keine Buchung übrig.
    assertThat(termine.load(first.id()).orElseThrow().isBuchbar())
        .as("erster Slot muss nach Rollback wieder buchbar sein")
        .isTrue();
    assertThat(allBuchungen()).hasSize(1);
  }

  @Test
  void nachtragen_twoWuenscheAtTheSameTimeOfDay_isRejected() {
    UUID klasse = persistKlasse("5a");
    UUID berg = persistLehrkraft("Anna", "Berg", "BER");
    UUID adler = persistLehrkraft("Carl", "Adler", "ADL");
    UUID bergLehrauftrag = persistLehrauftrag(berg, klasse, persistFach("Deutsch", "D"));
    UUID adlerLehrauftrag = persistLehrauftrag(adler, klasse, persistFach("Mathe", "M"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    Termin bergAtFourteen = termineOf(berg).get(0);
    Termin adlerAtFourteen = termineOf(adler).get(0);

    assertThatThrownBy(
            () ->
                nachtragen.nachtragen(
                    new NachtragenRequest(
                        "Eltern Müller",
                        "Kind Müller",
                        "eltern.mueller@example.com",
                        List.of(
                            new NachtragenWunsch(
                                bergLehrauftrag, bergAtFourteen.id().value(), null),
                            new NachtragenWunsch(
                                adlerLehrauftrag, adlerAtFourteen.id().value(), null)))))
        .isInstanceOf(ZeitkonfliktException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  @Test
  void nachtragen_atAbgeschlossenerSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    abschliessen(f.sprechtag().id().value());

    // Am Service vorbei an der Oberfläche: Die Route ist per URL für jeden Status erreichbar.
    assertThatThrownBy(() -> nachtragen.nachtragen(request(f.lehrauftrag(), termin)))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  @Test
  void nachtragen_atAbgesagterSprechtag_isRejected() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    absagen.absagen(f.sprechtag().id().value());

    assertThatThrownBy(() -> nachtragen.nachtragen(request(f.lehrauftrag(), termin)))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  @Test
  void nachtragen_atAbgeschlossenerSprechtagWithZeitkonflikt_reportsTheNotVeroeffentlichtError() {
    UUID klasse = persistKlasse("5a");
    UUID berg = persistLehrkraft("Anna", "Berg", "BER");
    UUID adler = persistLehrkraft("Carl", "Adler", "ADL");
    UUID bergLehrauftrag = persistLehrauftrag(berg, klasse, persistFach("Deutsch", "D"));
    UUID adlerLehrauftrag = persistLehrauftrag(adler, klasse, persistFach("Mathe", "M"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    Termin bergAtFourteen = termineOf(berg).get(0);
    Termin adlerAtFourteen = termineOf(adler).get(0);
    abschliessen(sprechtag.id().value());

    // Beides trifft zu — Zeitkonflikt und nicht veröffentlicht. Der grundsätzlichere Fehler muss
    // gewinnen, sonst würde das Beheben des Zeitkonflikts den Nachtrag nicht durchlassen.
    assertThatThrownBy(
            () ->
                nachtragen.nachtragen(
                    new NachtragenRequest(
                        "Eltern Müller",
                        "Kind Müller",
                        "eltern.mueller@example.com",
                        List.of(
                            new NachtragenWunsch(
                                bergLehrauftrag, bergAtFourteen.id().value(), null),
                            new NachtragenWunsch(
                                adlerLehrauftrag, adlerAtFourteen.id().value(), null)))))
        .isInstanceOf(SprechtagNotVeroeffentlichtException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  @Test
  void buchenAndNachtragen_useTheSameCheck_atTheSameSprechtag() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();
    // Ein Eltern-Submit belegt den ersten Slot …
    buchen.buchen(
        new BuchungRequest(
            "Eltern Schmidt",
            "Kind Schmidt",
            "schmidt@example.com",
            List.of(new BuchungsWunsch(f.lehrauftrag(), buchbare.get(0).id().value(), null))));

    // … der Organizer-Nachtrag sieht denselben belegten Slot und wird ebenso abgewiesen.
    Termin vergeben = termine.load(buchbare.get(0).id()).orElseThrow();
    assertThatThrownBy(() -> nachtragen.nachtragen(request(f.lehrauftrag(), vergeben)))
        .isInstanceOf(TerminVergebenException.class);
  }
}
