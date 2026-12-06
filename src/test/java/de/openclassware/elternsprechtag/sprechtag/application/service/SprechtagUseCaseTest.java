package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.PublicSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.Zugangsstand;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SupplementTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import de.openclassware.elternsprechtag.sprechtag.domain.RahmenFrozenException;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagAbgesagt;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHasBuchungenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotLoeschbarException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagVeroeffentlicht;
import de.openclassware.elternsprechtag.sprechtag.domain.StatusTransitionException;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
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
 * The Sprechtag use cases against a real database — successor of the old {@code
 * SprechtagServiceTest}.
 *
 * <p>What stands here needs the database or the seam between two aggregates: creating the Termine,
 * read models, domain events, discarding the Termine when reverting. The invariants of the
 * Sprechtag itself stand without Spring in {@code SprechtagTest} — where they apply.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
@RecordApplicationEvents
class SprechtagUseCaseTest extends AbstractServiceTest {

  @Autowired private ApplicationEvents events;

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  private SprechtagForm form(
      String title, LocalTime start, LocalTime end, int slot, UUID... klassen) {
    SprechtagForm form = new SprechtagForm();
    form.setTitle(title);
    form.setDate(DATE);
    form.setStart(start);
    form.setEnd(end);
    form.setSlotInMinutes(slot);
    form.setSchulkontakt(SCHULKONTAKT);
    form.setKlasseIds(
        Arrays.stream(klassen).collect(Collectors.toCollection(LinkedHashSet::new)));
    return form;
  }

  /**
   * A Klasse with one Lehrkraft — only then do Termine come into being at all on Veröffentlichen.
   */
  private UUID klasseWithLehrkraft(String name) {
    UUID klasse = persistKlasse(name);
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID fach = persistFach("Deutsch", "D");
    persistLehrauftrag(lehrkraft, klasse, fach);
    return klasse;
  }

  // --- Creating and editing -------------------------------------------------------------------

  @Test
  void create_createsAnEntwurfWithoutTermine() {
    UUID klasse = persistKlasse("5a");

    UUID id =
        createSprechtag.create(
            form("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    Sprechtag saved = loadSprechtag(id);
    assertThat(saved.title()).isEqualTo("Frühling");
    assertThat(saved.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(saved.klassen()).hasSize(1);
    assertThat(allTermine()).as("an Entwurf creates no Termine").isEmpty();
  }

  @Test
  void edit_keepsIdAndStatus() {
    UUID klasse = persistKlasse("5a");
    UUID id =
        createSprechtag.create(form("Alt", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    editSprechtag.edit(id, form("Neu", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(loadSprechtag(id).title()).isEqualTo("Neu");
    assertThat(loadSprechtag(id).status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(jdbc.queryForObject("select count(*) from sprechtage", Long.class)).isEqualTo(1);
  }

  /** #117 — a form with a foreign token does not roll the distributed link anew either. */
  @Test
  void edit_keepsTheAccessToken() {
    UUID klasse = persistKlasse("5a");
    UUID id =
        createSprechtag.create(form("Alt", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    String token = editSprechtag.loadForm(id).orElseThrow().getAccessToken();

    SprechtagForm changed =
        form("Neu", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    changed.setAccessToken(UUID.randomUUID().toString());
    editSprechtag.edit(id, changed);

    assertThat(token).isNotBlank();
    assertThat(loadSprechtag(id).accessToken().value()).isEqualTo(token);
  }

  @Test
  void formCarriesTheSchulkontaktAndTheKlassen() {
    UUID a = persistKlasse("5a");
    UUID b = persistKlasse("7a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, a, b);

    SprechtagForm loaded = editSprechtag.loadForm(sprechtag.id().value()).orElseThrow();

    assertThat(loaded.getTitle()).isEqualTo("Frühling");
    assertThat(loaded.getSchulkontakt()).isEqualTo(SCHULKONTAKT);
    assertThat(loaded.getKlasseIds()).containsExactlyInAnyOrder(a, b);
    assertThat(loaded.isRahmenFrozen()).as("an Entwurf is still open").isFalse();
  }

  /**
   * `ABDECKUNG.md` line 87 demands "locked", not "rejected": the form tells the user interface that
   * it should not offer these fields for input in the first place.
   */
  @Test
  void formOfAVeroeffentlichter_reportsTheFrozenRahmen() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, persistKlasse("5a"));

    assertThat(editSprechtag.loadForm(sprechtag.id().value()).orElseThrow().isRahmenFrozen())
        .isTrue();
  }

  @Test
  void create_withoutSchulkontakt_isNotSaved() {
    UUID klasse = persistKlasse("5a");
    SprechtagForm form =
        form("Entwurf", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    form.setSchulkontakt("   \n  ");

    assertThatThrownBy(() -> createSprechtag.create(form))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(jdbc.queryForObject("select count(*) from sprechtage", Long.class))
        .as("nothing created")
        .isZero();
  }

  @Test
  void create_withoutSlotdauer_isNotSaved() {
    UUID klasse = persistKlasse("5a");
    SprechtagForm form =
        form("Entwurf", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse);
    form.setSlotInMinutes(null);

    assertThatThrownBy(() -> createSprechtag.create(form))
        .isInstanceOf(IllegalArgumentException.class);
  }

  /** `ABDECKUNG.md` line 87 — the lock also applies through the form, not only at the aggregate. */
  @Test
  void edit_zeitfensterOfAVeroeffentlichter_isRejected() {
    UUID klasse = klasseWithLehrkraft("5a");
    UUID id =
        createSprechtag.create(
            form("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    veroeffentlichen.veroeffentlichen(id);

    assertThatThrownBy(
            () ->
                editSprechtag.edit(
                    id, form("Frühling", LocalTime.of(16, 0), LocalTime.of(18, 0), 15, klasse)))
        .isInstanceOf(RahmenFrozenException.class);

    assertThat(loadSprechtag(id).zeitfenster().start()).isEqualTo(LocalTime.of(14, 0));
  }

  /** `ABDECKUNG.md` line 90 — title and location stay changeable afterwards, too. */
  @Test
  void edit_titleOfAVeroeffentlichter_staysAllowed() {
    UUID klasse = klasseWithLehrkraft("5a");
    UUID id =
        createSprechtag.create(
            form("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    veroeffentlichen.veroeffentlichen(id);

    editSprechtag.edit(
        id, form("Frühling (Raumänderung)", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(loadSprechtag(id).title()).isEqualTo("Frühling (Raumänderung)");
  }

  /** `ABDECKUNG.md` line 93 — an abgesagter Sprechtag cannot be revived through "Speichern". */
  @Test
  void edit_ofAnAbgesagter_isRejected() {
    UUID klasse = persistKlasse("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ABGESAGT, klasse);

    assertThatThrownBy(
            () ->
                editSprechtag.edit(
                    sprechtag.id().value(),
                    form("Doch wieder da", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse)))
        .isInstanceOf(StatusTransitionException.class);

    assertThat(loadSprechtag(sprechtag.id().value()).status()).isEqualTo(SprechtagStatus.ABGESAGT);
  }

  // --- Veröffentlichen and creating the Termine -----------------------------------------------

  @Test
  void veroeffentlichen_createsOneTerminPerLehrkraftAndSlot() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);

    // 14:00–15:00 in 15-minute Slots => 4 Slots, one Lehrkraft => 4 Termine.
    assertThat(veroeffentlichen.veroeffentlichen(sprechtag.id().value()).createdTermine())
        .isEqualTo(4);
    assertThat(allTermine()).hasSize(4).allSatisfy(t -> assertThat(t.isBuchbar()).isTrue());
    assertThat(events.stream(SprechtagVeroeffentlicht.class))
        .extracting(SprechtagVeroeffentlicht::sprechtag)
        .containsExactly(sprechtag.id());
  }

  @Test
  void veroeffentlichen_discardsThePartialLastSlot() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Kurz", DATE, LocalTime.of(14, 0), LocalTime.of(14, 50), 20,
            SprechtagStatus.ENTWURF, klasse);

    // 14:00 and 14:20 fit; 14:40 + 20 = 15:00 lies behind 14:50.
    assertThat(veroeffentlichen.veroeffentlichen(sprechtag.id().value()).createdTermine())
        .isEqualTo(2);
  }

  /** `ABDECKUNG.md` line 94 — none of the selected Klassen has a Lehrauftrag. */
  @Test
  void veroeffentlichen_withoutLehrauftrag_reportsNoTermine() {
    UUID klasse = persistKlasse("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);

    assertThat(veroeffentlichen.veroeffentlichen(sprechtag.id().value()).withoutTermine()).isTrue();
    assertThat(loadSprechtag(sprechtag.id().value()).status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
  }

  @Test
  void createTermine_isIdempotent() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());

    // Saving an already veröffentlichter Sprechtag again creates no new Termine.
    editSprechtag.edit(
        sprechtag.id().value(),
        form("Frühling", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    assertThat(allTermine()).hasSize(4);
  }

  // --- Termine ergänzen -----------------------------------------------------------------------

  /** A Sprechtag veröffentlicht with Anna Berg; afterwards Ben Roth gets a Lehrauftrag in 5a. */
  private record LateLehrkraft(UUID sprechtag, UUID klasse, UUID lehrkraft) {}

  private LateLehrkraft sprechtagWithLateLehrkraft() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    UUID late = persistLehrkraft("Ben", "Roth", "ROT");
    persistLehrauftrag(late, klasse, persistFach("Mathe", "M"));
    return new LateLehrkraft(sprechtag.id().value(), klasse, late);
  }

  @Test
  void supplementTermine_listsOnlyTheLehrkraftWithoutTermine() {
    LateLehrkraft late = sprechtagWithLateLehrkraft();

    assertThat(supplementTermine.lehrkraefteWithoutTermine(late.sprechtag()))
        .extracting(SupplementTermine.LehrkraftRef::id)
        .containsExactly(late.lehrkraft());
    assertThat(supplementTermine.lehrkraefteWithoutTermine(late.sprechtag()))
        .extracting(SupplementTermine.LehrkraftRef::name)
        .containsExactly("Ben Roth");
  }

  @Test
  void supplementTermine_isEmptyForAnEntwurf() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag entwurf =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);

    assertThat(supplementTermine.lehrkraefteWithoutTermine(entwurf.id().value())).isEmpty();
    assertThat(supplementTermine.supplementTermine(entwurf.id().value())).isZero();
  }

  @Test
  void supplementTermine_createsOnlyTheMissingSlotsAndLeavesTheRestUntouched() {
    LateLehrkraft late = sprechtagWithLateLehrkraft();
    List<Termin> before = allTermine();
    assertThat(before).hasSize(4);

    int created = supplementTermine.supplementTermine(late.sprechtag());

    assertThat(created).isEqualTo(4);
    assertThat(termineOf(late.lehrkraft())).hasSize(4);
    assertThat(allTermine()).hasSize(8);
    assertThat(allTermine())
        .extracting(Termin::id)
        .containsAll(before.stream().map(Termin::id).toList());
    assertThat(supplementTermine.lehrkraefteWithoutTermine(late.sprechtag())).isEmpty();
  }

  @Test
  void supplementTermine_secondCallCreatesNothing() {
    LateLehrkraft late = sprechtagWithLateLehrkraft();
    supplementTermine.supplementTermine(late.sprechtag());

    assertThat(supplementTermine.supplementTermine(late.sprechtag())).isZero();
    assertThat(allTermine()).hasSize(8);
  }

  @Test
  void lehrkraftWithoutTermine_isNotOfferedUntilTheTermineAreSupplemented() {
    LateLehrkraft late = sprechtagWithLateLehrkraft();

    assertThat(viewBuchungOptions.loadLehrkraftOptions(late.sprechtag(), late.klasse()))
        .extracting(option -> option.lehrkraftId())
        .doesNotContain(late.lehrkraft())
        .hasSize(1);

    supplementTermine.supplementTermine(late.sprechtag());

    assertThat(viewBuchungOptions.loadLehrkraftOptions(late.sprechtag(), late.klasse()))
        .filteredOn(option -> option.lehrkraftId().equals(late.lehrkraft()))
        .singleElement()
        .satisfies(option -> assertThat(option.slots()).hasSize(4));
  }

  // --- Absagen and Abschließen ----------------------------------------------------------------

  @Test
  void absagen_raisesTheDomainEvent() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, persistKlasse("5a"));

    absagen.absagen(sprechtag.id().value());

    assertThat(events.stream(SprechtagAbgesagt.class))
        .extracting(SprechtagAbgesagt::sprechtag)
        .containsExactly(sprechtag.id());
  }

  // --- Back to Entwurf ------------------------------------------------------------------------

  /** `ABDECKUNG.md` line 91 — veröffentlicht too early, no Buchung yet: allowed. */
  @Test
  void revertToEntwurf_withoutBuchung_discardsTheTermine() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());

    revertToEntwurf.revertToEntwurf(sprechtag.id().value());

    assertThat(loadSprechtag(sprechtag.id().value()).status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(allTermine()).as("the Termine have lost their basis").isEmpty();
  }

  @Test
  void revertToEntwurf_makesTheRahmenChangeableAgain() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().value();
    veroeffentlichen.veroeffentlichen(id);
    revertToEntwurf.revertToEntwurf(id);

    editSprechtag.edit(id, form("Frühling", LocalTime.of(16, 0), LocalTime.of(17, 0), 30, klasse));
    veroeffentlichen.veroeffentlichen(id);

    // New Rahmen, calculated anew: 16:00–17:00 in 30-minute Slots => 2 Termine.
    assertThat(allTermine()).hasSize(2);
  }

  /** `ABDECKUNG.md` line 92 — back to Entwurf although there is a Buchung: prevented. */
  @Test
  void revertToEntwurf_afterABuchung_pointsToTheAbsage() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().value();
    veroeffentlichen.veroeffentlichen(id);
    firstTerminBuchen();

    assertThatThrownBy(() -> revertToEntwurf.revertToEntwurf(id))
        .isInstanceOf(SprechtagHasBuchungenException.class);

    assertThat(loadSprechtag(id).status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(allTermine()).as("nothing discarded").hasSize(4);
  }

  /** A stornierte Buchung counts, too: a Benachrichtigung went out nevertheless. */
  @Test
  void revertToEntwurf_afterAStorno_staysPrevented() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().value();
    veroeffentlichen.veroeffentlichen(id);
    firstTerminBuchen();
    stornieren(buchung -> true);

    assertThatThrownBy(() -> revertToEntwurf.revertToEntwurf(id))
        .isInstanceOf(SprechtagHasBuchungenException.class);
  }

  // --- Löschen (#132) -------------------------------------------------------------------------

  @Test
  void loeschen_removesTheEntwurf() {
    UUID klasse = persistKlasse("5a");
    UUID id =
        createSprechtag.create(
            form("Fehlgriff", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));

    loeschen.loeschen(id);

    assertThat(sprechtage.load(SprechtagId.of(id))).isEmpty();
    assertThat(viewSprechtagOverview.all()).isEmpty();
  }

  /**
   * The way back to the Entwurf has already discarded the Termine — nothing holds up the Löschen.
   */
  @Test
  void loeschen_ofAnEntwurfRevertedTo_succeeds() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().value();
    veroeffentlichen.veroeffentlichen(id);
    revertToEntwurf.revertToEntwurf(id);

    loeschen.loeschen(id);

    assertThat(sprechtage.load(sprechtag.id())).isEmpty();
  }

  /** A veröffentlichter Sprechtag is abgesagt, not gelöscht — Termine and status stay. */
  @Test
  void loeschen_ofAVeroeffentlichter_isRejected() {
    UUID klasse = klasseWithLehrkraft("5a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    UUID id = sprechtag.id().value();
    veroeffentlichen.veroeffentlichen(id);

    assertThatThrownBy(() -> loeschen.loeschen(id))
        .isInstanceOf(SprechtagNotLoeschbarException.class);

    assertThat(loadSprechtag(id).status()).isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(allTermine()).as("nothing discarded").hasSize(4);
  }

  /** Double click or second tab: what is already gone is no error. */
  @Test
  void loeschen_ofAnUnknownSprechtag_isNoError() {
    UUID klasse = persistKlasse("5a");
    UUID id =
        createSprechtag.create(
            form("Fehlgriff", LocalTime.of(14, 0), LocalTime.of(15, 0), 15, klasse));
    loeschen.loeschen(id);

    loeschen.loeschen(id);

    assertThat(sprechtage.load(SprechtagId.of(id))).isEmpty();
  }

  // --- Duplicating and read models ------------------------------------------------------------

  @Test
  void duplicate_createsAnEntwurfWithItsOwnToken() {
    UUID klasse = persistKlasse("5a");
    Sprechtag original =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, klasse);

    Sprechtag copy = loadSprechtag(duplicateSprechtag.duplicate(original.id().value()));

    assertThat(copy.status()).isEqualTo(SprechtagStatus.ENTWURF);
    assertThat(copy.accessToken()).isNotEqualTo(original.accessToken());
    assertThat(copy.schulkontakt()).isEqualTo(original.schulkontakt());
    assertThat(copy.klassen()).isEqualTo(original.klassen());
  }

  @Test
  void overview_isSortedByDateAndCarriesTheNamesOfTheKlassen() {
    UUID klasse = persistKlasse("5a");
    persistSprechtag(
        "Später", LocalDate.of(2026, 9, 1), LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
        SprechtagStatus.ENTWURF, klasse);
    persistSprechtag(
        "Früher", LocalDate.of(2026, 3, 1), LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
        SprechtagStatus.ENTWURF, klasse);

    List<SprechtagRow> rows = viewSprechtagOverview.all();

    assertThat(rows).extracting(SprechtagRow::title).containsExactly("Früher", "Später");
    assertThat(rows.get(0).klassen()).containsExactly("5a");
  }

  @Test
  void open_byTokenReturnsTheSelectableKlassen() {
    UUID a = persistKlasse("5a");
    UUID b = persistKlasse("7a");
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.VEROEFFENTLICHT, a, b);

    PublicSprechtag opened =
        openZugangsLink.open(sprechtag.accessToken().value()).orElseThrow();

    assertThat(opened.zugangsstand()).isEqualTo(Zugangsstand.BUCHBAR);
    assertThat(opened.klassen()).extracting("name").containsExactly("5a", "7a");
  }

  @Test
  void open_ofAnAbgesagterIsNotBuchbar() {
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ABGESAGT, persistKlasse("5a"));

    PublicSprechtag opened =
        openZugangsLink.open(sprechtag.accessToken().value()).orElseThrow();

    assertThat(opened.zugangsstand()).isEqualTo(Zugangsstand.ABGESAGT);
  }

  @Test
  void open_withUnknownToken_returnsNothing() {
    assertThat(openZugangsLink.open(UUID.randomUUID().toString())).isEmpty();
    assertThat(openZugangsLink.open("  ")).isEmpty();
  }

  // --- Affected Empfänger before the Absage ---------------------------------------------------

  /**
   * The number in the confirmation dialog has to mean the same set as the later dispatch: active
   * Buchungen, once per address and Schüler (ADR 0007). Two Termine of the same Schüler are one
   * mail and thereby one Empfänger affected; a stornierte Buchung is none.
   */
  @Test
  void affectedEmpfaenger_areCountedOncePerAddressAndSchueler_withoutStornierte() {
    UUID sprechtag = veroeffentlichterSprechtagWithFourSlots();
    List<Termin> slots = allTermine();
    UUID lehrauftrag = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buchen(lehrauftrag, slots.get(0), "a@example.com");
    buchen(lehrauftrag, slots.get(1), "a@example.com");
    buchen(lehrauftrag, slots.get(2), "b@example.com");
    stornieren(buchung -> buchung.familie().email().equals("b@example.com"));

    assertThat(absagen.countAffectedEmpfaenger(sprechtag)).isEqualTo(1);
  }

  /** Siblings — or Familien at the Stellvertreteradresse — get an Absage of their own each. */
  @Test
  void affectedEmpfaenger_atOneAddress_countPerSchueler() {
    UUID sprechtag = veroeffentlichterSprechtagWithFourSlots();
    List<Termin> slots = allTermine();
    UUID lehrauftrag = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buchen(lehrauftrag, slots.get(0), "Lena Müller", "sekretariat@schule.example");
    buchen(lehrauftrag, slots.get(1), "Ben Yilmaz", "sekretariat@schule.example");

    assertThat(absagen.countAffectedEmpfaenger(sprechtag)).isEqualTo(2);
  }

  @Test
  void affectedEmpfaenger_withoutActiveBuchung_areNone() {
    assertThat(absagen.countAffectedEmpfaenger(veroeffentlichterSprechtagWithFourSlots())).isZero();
  }

  // --- Helpers --------------------------------------------------------------------------------

  /** A veröffentlichter Sprechtag with one Lehrkraft — four Slots of 15 minutes each. */
  private UUID veroeffentlichterSprechtagWithFourSlots() {
    UUID klasse = persistKlasse("5a");
    persistLehrauftrag(
        persistLehrkraft("Anna", "Berg", "BER"), klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return sprechtag.id().value();
  }

  private void buchen(UUID lehrauftrag, Termin termin, String email) {
    buchen(lehrauftrag, termin, "Kind " + email, email);
  }

  private void buchen(UUID lehrauftrag, Termin termin, String schueler, String email) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern " + email,
            schueler,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
  }

  private void firstTerminBuchen() {
    Termin termin = allTermine().get(0);
    UUID lehrauftragId = jdbc.queryForObject("select id from lehrauftrag limit 1", UUID.class);
    buchen.buchen(
        new BuchungRequest(
            "Elke Elternteil",
            "Karl Kind",
            "eltern@example.com",
            List.of(new BuchungsWunsch(lehrauftragId, termin.id().value(), null))));
  }

  // --- Selection of Klassen -------------------------------------------------------------------

  @Test
  void selectableKlassen_whenCreating_offersOnlyActiveKlassen() {
    UUID active = persistKlasse("5a");
    UUID stillgelegt = persistKlasse("7b");
    maintainStammdaten.klasseStilllegen(stillgelegt);

    assertThat(selectKlassen.selectableKlassen(Set.of()))
        .extracting(SelectKlassen.KlasseOption::id)
        .containsExactly(active);
  }

  /**
   * The case that would otherwise silently take a Klasse away from an Entwurf: the form can only
   * write back what it offers. Whoever only changes the title must not lose the Klasse stillgelegt
   * in the meantime by doing so.
   */
  @Test
  void selectableKlassen_whenEditing_keepsTheAlreadySelectedStillgelegteKlasse() {
    UUID active = persistKlasse("5a");
    UUID stillgelegt = persistKlasse("7b");
    maintainStammdaten.klasseStilllegen(stillgelegt);

    assertThat(selectKlassen.selectableKlassen(Set.of(stillgelegt)))
        .extracting(SelectKlassen.KlasseOption::id)
        .containsExactly(active, stillgelegt);
  }
}
