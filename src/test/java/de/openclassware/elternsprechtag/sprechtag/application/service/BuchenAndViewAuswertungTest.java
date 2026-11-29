package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.Notiz;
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
 * The use cases Buchen, ViewAuswertung and ViewBuchungOptions against a real database — successor
 * of the old {@code BuchungServiceTest}.
 *
 * <p>What is checked here needs the database: rollback, optimistic locking, putting two ports
 * together into one read model. The core rule <em>one Slot, one Buchung</em>, by contrast, stands
 * without Spring and without a database in {@code TerminTest} — it belongs into the aggregate.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
class BuchenAndViewAuswertungTest extends AbstractServiceTest {

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  /** A veröffentlichter Sprechtag with one Lehrkraft (4 Slots created). */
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

  private BuchungRequest request(UUID lehrauftrag, Termin... termine) {
    List<BuchungsWunsch> wuensche =
        Arrays.stream(termine)
            .map(t -> new BuchungsWunsch(lehrauftrag, t.id().value(), "Bitte pünktlich"))
            .toList();
    return new BuchungRequest(
        "Eltern Müller", "Kind Müller", "eltern.mueller@example.com", wuensche);
  }

  @Test
  void loadLehrkraftOptions_returnsLehrkraftWithSlotsAndFaecher() {
    Fixture f = veroeffentlichterSprechtag();

    List<LehrkraftOption> options =
        viewBuchungOptions.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(options).hasSize(1);
    LehrkraftOption option = options.get(0);
    assertThat(option.lehrauftragId()).isEqualTo(f.lehrauftrag());
    assertThat(option.faecher()).containsExactly("Deutsch");
    assertThat(option.slots()).hasSize(4);
    assertThat(option.slots()).allSatisfy(slot -> assertThat(slot.buchbar()).isTrue());
  }

  @Test
  void loadLehrkraftOptions_vergebenerSlot_isNoLongerBuchbar() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen.buchen(request(f.lehrauftrag(), termin));

    List<LehrkraftOption> options =
        viewBuchungOptions.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(options.get(0).slots())
        .filteredOn(slot -> slot.terminId().equals(termin.id().value()))
        .singleElement()
        .satisfies(slot -> assertThat(slot.buchbar()).isFalse());
  }

  @Test
  void loadLehrkraftOptions_entfallenerSlot_isNotBuchbar() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    termin.markEntfallen();
    termine.save(termin);

    List<LehrkraftOption> options =
        viewBuchungOptions.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(options.get(0).slots())
        .filteredOn(slot -> slot.terminId().equals(termin.id().value()))
        .singleElement()
        .satisfies(slot -> assertThat(slot.buchbar()).isFalse());
  }

  @Test
  void buchen_happyPath_createsBuchungAndMakesTerminVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);

    int gebucht = buchen.buchen(request(f.lehrauftrag(), termin));

    assertThat(gebucht).isEqualTo(1);
    assertThat(allBuchungen()).hasSize(1);
    Buchung persisted = allBuchungen().get(0);
    assertThat(persisted.isActive()).isTrue();
    assertThat(persisted.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(persisted.familie().email()).isEqualTo("eltern.mueller@example.com");
    assertThat(termine.load(termin.id()).orElseThrow().isBuchbar()).isFalse();
  }

  @Test
  void buchen_freezesBuchungsziel() {
    Fixture f = veroeffentlichterSprechtag();

    buchen.buchen(request(f.lehrauftrag(), allTermine().get(0)));

    assertThat(allBuchungen().get(0).buchungsziel())
        .satisfies(
            buchungsziel -> {
              assertThat(buchungsziel.origin().value()).isEqualTo(f.lehrauftrag());
              assertThat(buchungsziel.lehrkraftName()).isEqualTo("Anna Berg");
              assertThat(buchungsziel.lehrkraftKuerzel()).isEqualTo("BER");
              assertThat(buchungsziel.klasse()).isEqualTo("5a");
              assertThat(buchungsziel.fach()).isEqualTo("Deutsch");
            });
  }

  @Test
  void buchen_persistsElternEmail_onEveryBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();

    buchen.buchen(request(f.lehrauftrag(), buchbare.get(0), buchbare.get(1)));

    assertThat(allBuchungen())
        .hasSize(2)
        .allSatisfy(
            b -> assertThat(b.familie().email()).isEqualTo("eltern.mueller@example.com"));
  }

  @Test
  void buchen_notizPerWunsch_persistedOnItsOwnBuchung() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();

    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Kind Müller",
            "eltern.mueller@example.com",
            List.of(
                new BuchungsWunsch(
                    f.lehrauftrag(), buchbare.get(0).id().value(), "Erstes Anliegen"),
                new BuchungsWunsch(
                    f.lehrauftrag(), buchbare.get(1).id().value(), "Zweites Anliegen"))));

    assertThat(allTermine())
        .filteredOn(termin -> termin.activeBuchung().isPresent())
        .extracting(
            termin -> termin.id().value(),
            termin -> termin.activeBuchung().orElseThrow().notiz().map(Notiz::text).orElse(null))
        .containsExactlyInAnyOrder(
            tuple(buchbare.get(0).id().value(), "Erstes Anliegen"),
            tuple(buchbare.get(1).id().value(), "Zweites Anliegen"));
  }

  @Test
  void buchen_wunschWithoutNotiz_persistsBuchungWithoutNotiz() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);

    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Kind Müller",
            "eltern.mueller@example.com",
            List.of(new BuchungsWunsch(f.lehrauftrag(), termin.id().value(), null))));

    assertThat(allBuchungen().get(0).notiz()).isEmpty();
  }

  @Test
  void buchen_multipleWuensche_allGebucht() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();

    int gebucht = buchen.buchen(request(f.lehrauftrag(), buchbare.get(0), buchbare.get(1)));

    assertThat(gebucht).isEqualTo(2);
    assertThat(allBuchungen()).hasSize(2);
    assertThat(termine.load(buchbare.get(0).id()).orElseThrow().isBuchbar()).isFalse();
    assertThat(termine.load(buchbare.get(1).id()).orElseThrow().isBuchbar()).isFalse();
  }

  @Test
  void buchen_slotAlreadyVergeben_throwsAndPersistsNothing() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen.buchen(request(f.lehrauftrag(), termin));

    Termin outdated = termine.load(termin.id()).orElseThrow();
    assertThatThrownBy(() -> buchen.buchen(request(f.lehrauftrag(), outdated)))
        .isInstanceOf(TerminVergebenException.class);
    assertThat(allBuchungen()).hasSize(1);
  }

  @Test
  void buchen_allOrNothing_rollsBackEarlierSlotWhenLaterSlotVergeben() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> buchbare = allTermine();
    Termin first = buchbare.get(0);
    Termin second = buchbare.get(1);
    // The second Slot becomes vergeben in the meantime — to another Familie.
    buchen.buchen(
        new BuchungRequest(
            "Eltern Schmidt",
            "Kind Schmidt",
            "schmidt@example.com",
            List.of(new BuchungsWunsch(f.lehrauftrag(), second.id().value(), null))));

    assertThatThrownBy(() -> buchen.buchen(request(f.lehrauftrag(), first, second)))
        .isInstanceOf(TerminVergebenException.class);

    // Crown jewel: the first Slot, already processed, was rolled back, no Buchung left.
    assertThat(termine.load(first.id()).orElseThrow().isBuchbar())
        .as("first Slot must be buchbar again after the rollback")
        .isTrue();
    assertThat(allBuchungen()).hasSize(1);
  }

  // The version conflict at the root needs real concurrency and therefore stands where it occurs:
  // in TerminePersistenceAdapterTest. Here only the translation into TerminVergebenException is of
  // interest, and that is three lines in the try/catch of the use case.

  // --- Zeitkonflikt within a Buchungsvorgang ---
  // The rule itself belongs into the Buchungsvorgang (ADR 0005), not into the aggregate — that is
  // why it stands only here and not additionally in TerminTest.

  @Test
  void buchen_twoWuenscheAtTheSameTimeOfDay_isRejected() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    Termin bergAtFourteen = termineOf(f.berg()).get(0);
    Termin adlerAtFourteen = termineOf(f.adler()).get(0);

    assertThatThrownBy(
            () ->
                buchen.buchen(
                    new BuchungRequest(
                        "Eltern Müller",
                        "Kind Müller",
                        "eltern.mueller@example.com",
                        List.of(
                            new BuchungsWunsch(
                                f.bergLehrauftrag(), bergAtFourteen.id().value(), null),
                            new BuchungsWunsch(
                                f.adlerLehrauftrag(), adlerAtFourteen.id().value(), null)))))
        .isInstanceOf(ZeitkonfliktException.class);

    assertThat(allBuchungen()).isEmpty();
  }

  @Test
  void buchen_differentTimesOfDay_staysUnchanged() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    Termin bergAtFourteen = termineOf(f.berg()).get(0);
    Termin adlerAtQuarterPastFourteen = termineOf(f.adler()).get(1);

    int gebucht =
        buchen.buchen(
            new BuchungRequest(
                "Eltern Müller",
                "Kind Müller",
                "eltern.mueller@example.com",
                List.of(
                    new BuchungsWunsch(f.bergLehrauftrag(), bergAtFourteen.id().value(), null),
                    new BuchungsWunsch(
                        f.adlerLehrauftrag(), adlerAtQuarterPastFourteen.id().value(), null))));

    assertThat(gebucht).isEqualTo(2);
    assertThat(allBuchungen()).hasSize(2);
  }

  @Test
  void buchen_sameTimeOfDayInDifferentBuchungsvorgaenge_staysAllowed() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    Termin bergAtFourteen = termineOf(f.berg()).get(0);
    Termin adlerAtFourteen = termineOf(f.adler()).get(0);
    buchen(f.bergLehrauftrag(), bergAtFourteen, "Eltern Müller", "Kind Müller", null);

    int gebucht =
        buchen.buchen(
            new BuchungRequest(
                "Eltern Schmidt",
                "Kind Schmidt",
                "schmidt@example.com",
                List.of(
                    new BuchungsWunsch(
                        f.adlerLehrauftrag(), adlerAtFourteen.id().value(), null))));

    assertThat(gebucht).isEqualTo(1);
    assertThat(allBuchungen()).hasSize(2);
  }

  // --- Auswertung (Termin plan per Lehrkraft) ---

  /** Veröffentlichter Sprechtag, Klasse 5a with two Lehrkräfte (Adler < Berg alphabetically). */
  private record AuswertungFixture(
      Sprechtag sprechtag,
      UUID klasse,
      UUID berg,
      UUID bergLehrauftrag,
      UUID adler,
      UUID adlerLehrauftrag) {}

  private AuswertungFixture veroeffentlichterSprechtagWithTwoLehrkraefte() {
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
    return new AuswertungFixture(sprechtag, klasse, berg, bergLehrauftrag, adler, adlerLehrauftrag);
  }

  private void buchen(
      UUID lehrauftrag, Termin termin, String eltern, String schueler, String notiz) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), notiz))));
  }

  private LehrkraftPlan planOf(SprechtagAuswertung auswertung, UUID lehrkraft) {
    return auswertung.plans().stream()
        .filter(plan -> plan.lehrkraftId().equals(lehrkraft))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void viewAuswertung_returnsAllParticipatingLehrkraefte_sortedByLastName() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.title()).isEqualTo("Frühling");
    assertThat(auswertung.date()).isEqualTo(DATE);
    assertThat(auswertung.plans())
        .extracting(LehrkraftPlan::displayName)
        .containsExactly("Carl Adler", "Anna Berg");
  }

  @Test
  void viewAuswertung_lehrkraftWithoutBuchung_hasZeroCountAndEmptyRows() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    buchen(f.bergLehrauftrag(), termineOf(f.berg()).get(0), "Eltern A", "Kind A", "n");

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan adler = planOf(auswertung, f.adler());
    assertThat(adler.count()).isZero();
    assertThat(adler.rows()).isEmpty();
  }

  @Test
  void viewAuswertung_stornierteBuchungenExcluded_activeIncluded() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    List<Termin> bergSlots = termineOf(f.berg());
    buchen(f.bergLehrauftrag(), bergSlots.get(0), "Eltern A", "Kind A", "n1");
    buchen(f.bergLehrauftrag(), bergSlots.get(1), "Eltern B", "Kind B", "n2");
    stornieren(buchung -> buchung.familie().schuelerName().equals("Kind A"));

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan berg = planOf(auswertung, f.berg());
    assertThat(berg.count()).isEqualTo(1);
    assertThat(berg.rows()).extracting(BuchungRow::schuelerName).containsExactly("Kind B");
  }

  @Test
  void viewAuswertung_rowFields_areMappedCorrectly() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    Termin slot = termineOf(f.berg()).get(0); // 14:00
    buchen(f.bergLehrauftrag(), slot, "Eltern Müller", "Lukas Müller", "Leistung besprechen");

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    BuchungRow row = planOf(auswertung, f.berg()).rows().get(0);
    assertThat(row.startTime()).isEqualTo(LocalTime.of(14, 0));
    assertThat(row.schuelerName()).isEqualTo("Lukas Müller");
    assertThat(row.klasse()).isEqualTo("5a");
    assertThat(row.fach()).isEqualTo("Deutsch");
    assertThat(row.elternName()).isEqualTo("Eltern Müller");
    assertThat(row.notiz()).isEqualTo("Leistung besprechen");
  }

  @Test
  void viewAuswertung_staysStable_whenTheLehrauftragDisappears() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    buchen(f.bergLehrauftrag(), termineOf(f.berg()).get(0), "Eltern Müller", "Lukas Müller", "n");
    // The coming import makes Lehraufträge disappear; the Buchung keeps its state itself.
    jdbc.update("delete from lehrauftrag where id = ?", f.bergLehrauftrag());

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    BuchungRow row = planOf(auswertung, f.berg()).rows().get(0);
    assertThat(row.klasse()).isEqualTo("5a");
    assertThat(row.fach()).isEqualTo("Deutsch");
  }

  @Test
  void viewAuswertung_notizAppearsOnlyAtItsLehrkraft() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();

    // One submit to both Lehrkräfte — every Wunsch carries its own Notiz.
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "eltern@example.com",
            List.of(
                new BuchungsWunsch(
                    f.bergLehrauftrag(),
                    termineOf(f.berg()).get(0).id().value(),
                    "Nur für Berg"),
                new BuchungsWunsch(
                    f.adlerLehrauftrag(),
                    termineOf(f.adler()).get(1).id().value(),
                    "Nur für Adler"))));

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).rows())
        .extracting(BuchungRow::notiz)
        .containsExactly("Nur für Berg");
    assertThat(planOf(auswertung, f.adler()).rows())
        .extracting(BuchungRow::notiz)
        .containsExactly("Nur für Adler");
  }

  @Test
  void viewAuswertung_buchungenPerLehrkraft_sortedByStartTime() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    List<Termin> slots = termineOf(f.berg());
    // Deliberately gebucht in twisted order — the Auswertung has to sort chronologically.
    buchen(f.bergLehrauftrag(), slots.get(2), "E3", "K3", "n"); // 14:30
    buchen(f.bergLehrauftrag(), slots.get(0), "E1", "K1", "n"); // 14:00
    buchen(f.bergLehrauftrag(), slots.get(1), "E2", "K2", "n"); // 14:15

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).rows())
        .extracting(BuchungRow::startTime)
        .containsExactly(LocalTime.of(14, 0), LocalTime.of(14, 15), LocalTime.of(14, 30));
  }

  @Test
  void viewAuswertung_countPerLehrkraft_matchesActiveBuchungen() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    List<Termin> bergSlots = termineOf(f.berg());
    buchen(f.bergLehrauftrag(), bergSlots.get(0), "E1", "K1", "n");
    buchen(f.bergLehrauftrag(), bergSlots.get(1), "E2", "K2", "n");
    buchen(f.adlerLehrauftrag(), termineOf(f.adler()).get(0), "E3", "K3", "n");

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).count()).isEqualTo(2);
    assertThat(planOf(auswertung, f.adler()).count()).isEqualTo(1);
  }

  @Test
  void viewAuswertung_entfallenCount_countsOnlyEntfalleneTermineOfThisLehrkraft() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    List<Termin> bergSlots = termineOf(f.berg());
    recordAusfall.recordAusfall(
        List.of(bergSlots.get(0).id().value(), bergSlots.get(1).id().value()));

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).entfallenCount()).isEqualTo(2);
    assertThat(planOf(auswertung, f.adler()).entfallenCount()).isZero();
  }

  @Test
  void viewAuswertung_allDayAusfall_lehrkraftStaysVisibleWithNoticeAndWithoutBuchung() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    List<Termin> bergSlots = termineOf(f.berg());
    buchen(f.bergLehrauftrag(), bergSlots.get(0), "Eltern A", "Kind A", "n");
    recordAusfall.recordAusfall(bergSlots.stream().map(t -> t.id().value()).toList());

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan berg = planOf(auswertung, f.berg());
    assertThat(berg.count()).isZero();
    assertThat(berg.rows()).isEmpty();
    assertThat(berg.entfallenCount()).isEqualTo(bergSlots.size());
  }

  @Test
  void viewAuswertung_lehrkraftWithoutLehrauftrag_getsTheNoticeToo() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();
    Termin gebucht = termineOf(f.berg()).get(0);
    Termin entfallen = termineOf(f.berg()).get(1);
    buchen(f.bergLehrauftrag(), gebucht, "Eltern Müller", "Lukas Müller", "n");
    recordAusfall.recordAusfall(List.of(entfallen.id().value()));
    // The coming import makes Lehraufträge disappear; the Auswertung stays stable nevertheless.
    jdbc.update("delete from lehrauftrag where id = ?", f.bergLehrauftrag());

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).entfallenCount()).isEqualTo(1);
  }

  @Test
  void viewAuswertung_sprechtagWithoutAnyBuchung_returnsAllLehrkraefteWithZero() {
    AuswertungFixture f = veroeffentlichterSprechtagWithTwoLehrkraefte();

    SprechtagAuswertung auswertung =
        viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.plans()).hasSize(2);
    assertThat(auswertung.plans())
        .allSatisfy(
            plan -> {
              assertThat(plan.count()).isZero();
              assertThat(plan.rows()).isEmpty();
            });
  }

  @Test
  void viewAuswertung_unknownSprechtag_returnsEmpty() {
    assertThat(viewAuswertung.viewAuswertung(UUID.randomUUID())).isEmpty();
  }

  @Test
  void buchen_terminAndLehrauftragOfDifferentLehrkraefte_throwsIllegalArgument() {
    Fixture f = veroeffentlichterSprechtag();
    // Second Lehrkraft with a Lehrauftrag of its own (but without Termine created).
    UUID other = persistLehrkraft("Bob", "Klein", "KLE");
    UUID otherLehrauftrag = persistLehrauftrag(other, f.klasse(), persistFach("Mathe", "M"));
    Termin terminOfFirstLehrkraft = allTermine().get(0);

    assertThatThrownBy(() -> buchen.buchen(request(otherLehrauftrag, terminOfFirstLehrkraft)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(allBuchungen()).isEmpty();
  }
}
