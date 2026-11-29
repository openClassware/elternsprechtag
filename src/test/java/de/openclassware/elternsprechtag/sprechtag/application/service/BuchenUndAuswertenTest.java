package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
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
 * Die Use Cases Buchen, Auswerten und Buchungsoptionen gegen eine echte Datenbank — Nachfolger des
 * alten {@code BuchungServiceTest}.
 *
 * <p>Was hier geprüft wird, braucht die Datenbank: Rollback, optimistisches Sperren, die
 * Zusammenführung zweier Ports zu einem Read-Modell. Die Kernregel <em>ein Slot, eine Buchung</em>
 * steht dagegen ohne Spring und ohne Datenbank in {@code TerminTest} — sie gehört ins Aggregat.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class BuchenUndAuswertenTest extends AbstractServiceTest {

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  /** Ein veröffentlichter Sprechtag mit einer Lehrkraft (4 materialisierte Slots). */
  private record Fixture(Sprechtag sprechtag, UUID klasse, UUID lehrauftrag, UUID lehrkraft) {}

  private Fixture publishedSprechtag() {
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

  private BuchungRequest anfrage(UUID lehrauftrag, Termin... termine) {
    List<BuchungsWunsch> wuensche =
        Arrays.stream(termine)
            .map(t -> new BuchungsWunsch(lehrauftrag, t.id().value(), "Bitte pünktlich"))
            .toList();
    return new BuchungRequest(
        "Eltern Müller", "Kind Müller", "eltern.mueller@example.com", wuensche);
  }

  @Test
  void ladeLehrkraftOptionen_returnsTeacherWithSlotsAndSubjects() {
    Fixture f = publishedSprechtag();

    List<LehrkraftOption> optionen =
        buchungsoptionen.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(optionen).hasSize(1);
    LehrkraftOption option = optionen.get(0);
    assertThat(option.lehrauftragId()).isEqualTo(f.lehrauftrag());
    assertThat(option.faecher()).containsExactly("Deutsch");
    assertThat(option.slots()).hasSize(4);
    assertThat(option.slots()).allSatisfy(slot -> assertThat(slot.buchbar()).isTrue());
  }

  @Test
  void ladeLehrkraftOptionen_gebuchterSlot_istNichtMehrWaehlbar() {
    Fixture f = publishedSprechtag();
    Termin termin = alleTermine().get(0);
    buchen.buchen(anfrage(f.lehrauftrag(), termin));

    List<LehrkraftOption> optionen =
        buchungsoptionen.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(optionen.get(0).slots())
        .filteredOn(slot -> slot.terminId().equals(termin.id().value()))
        .singleElement()
        .satisfies(slot -> assertThat(slot.buchbar()).isFalse());
  }

  @Test
  void ladeLehrkraftOptionen_entfallenerSlot_istNichtWaehlbar() {
    Fixture f = publishedSprechtag();
    Termin termin = alleTermine().get(0);
    termin.markEntfallen();
    termine.save(termin);

    List<LehrkraftOption> optionen =
        buchungsoptionen.loadLehrkraftOptions(f.sprechtag().id().value(), f.klasse());

    assertThat(optionen.get(0).slots())
        .filteredOn(slot -> slot.terminId().equals(termin.id().value()))
        .singleElement()
        .satisfies(slot -> assertThat(slot.buchbar()).isFalse());
  }

  @Test
  void buchen_happyPath_createsBuchungAndMarksTerminBelegt() {
    Fixture f = publishedSprechtag();
    Termin termin = alleTermine().get(0);

    int gebucht = buchen.buchen(anfrage(f.lehrauftrag(), termin));

    assertThat(gebucht).isEqualTo(1);
    assertThat(alleBuchungen()).hasSize(1);
    Buchung persisted = alleBuchungen().get(0);
    assertThat(persisted.isActive()).isTrue();
    assertThat(persisted.familie().elternName()).isEqualTo("Eltern Müller");
    assertThat(persisted.familie().email()).isEqualTo("eltern.mueller@example.com");
    assertThat(termine.load(termin.id()).orElseThrow().isBuchbar()).isFalse();
  }

  @Test
  void buchen_friertBuchungszielEin() {
    Fixture f = publishedSprechtag();

    buchen.buchen(anfrage(f.lehrauftrag(), alleTermine().get(0)));

    assertThat(alleBuchungen().get(0).buchungsziel())
        .satisfies(
            ziel -> {
              assertThat(ziel.origin().value()).isEqualTo(f.lehrauftrag());
              assertThat(ziel.lehrkraftName()).isEqualTo("Anna Berg");
              assertThat(ziel.lehrkraftKuerzel()).isEqualTo("BER");
              assertThat(ziel.klasse()).isEqualTo("5a");
              assertThat(ziel.fach()).isEqualTo("Deutsch");
            });
  }

  @Test
  void buchen_persistsElternEmail_onEveryBuchung() {
    Fixture f = publishedSprechtag();
    List<Termin> frei = alleTermine();

    buchen.buchen(anfrage(f.lehrauftrag(), frei.get(0), frei.get(1)));

    assertThat(alleBuchungen())
        .hasSize(2)
        .allSatisfy(
            b -> assertThat(b.familie().email()).isEqualTo("eltern.mueller@example.com"));
  }

  @Test
  void buchen_notizJeWunsch_persistedOnItsOwnBuchung() {
    Fixture f = publishedSprechtag();
    List<Termin> frei = alleTermine();

    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Kind Müller",
            "eltern.mueller@example.com",
            List.of(
                new BuchungsWunsch(
                    f.lehrauftrag(), frei.get(0).id().value(), "Erstes Anliegen"),
                new BuchungsWunsch(
                    f.lehrauftrag(), frei.get(1).id().value(), "Zweites Anliegen"))));

    assertThat(alleTermine())
        .filteredOn(termin -> termin.activeBuchung().isPresent())
        .extracting(
            termin -> termin.id().value(),
            termin -> termin.activeBuchung().orElseThrow().notiz().map(Notiz::text).orElse(null))
        .containsExactlyInAnyOrder(
            tuple(frei.get(0).id().value(), "Erstes Anliegen"),
            tuple(frei.get(1).id().value(), "Zweites Anliegen"));
  }

  @Test
  void buchen_wunschOhneNotiz_persistsBuchungOhneNotiz() {
    Fixture f = publishedSprechtag();
    Termin termin = alleTermine().get(0);

    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Kind Müller",
            "eltern.mueller@example.com",
            List.of(new BuchungsWunsch(f.lehrauftrag(), termin.id().value(), null))));

    assertThat(alleBuchungen().get(0).notiz()).isEmpty();
  }

  @Test
  void buchen_multipleWuensche_allBooked() {
    Fixture f = publishedSprechtag();
    List<Termin> frei = alleTermine();

    int gebucht = buchen.buchen(anfrage(f.lehrauftrag(), frei.get(0), frei.get(1)));

    assertThat(gebucht).isEqualTo(2);
    assertThat(alleBuchungen()).hasSize(2);
    assertThat(termine.load(frei.get(0).id()).orElseThrow().isBuchbar()).isFalse();
    assertThat(termine.load(frei.get(1).id()).orElseThrow().isBuchbar()).isFalse();
  }

  @Test
  void buchen_slotAlreadyBelegt_throwsAndPersistsNothing() {
    Fixture f = publishedSprechtag();
    Termin termin = alleTermine().get(0);
    buchen.buchen(anfrage(f.lehrauftrag(), termin));

    Termin veraltet = termine.load(termin.id()).orElseThrow();
    assertThatThrownBy(() -> buchen.buchen(anfrage(f.lehrauftrag(), veraltet)))
        .isInstanceOf(TerminVergebenException.class);
    assertThat(alleBuchungen()).hasSize(1);
  }

  @Test
  void buchen_allOrNothing_rollsBackEarlierSlotWhenLaterSlotTaken() {
    Fixture f = publishedSprechtag();
    List<Termin> frei = alleTermine();
    Termin first = frei.get(0);
    Termin second = frei.get(1);
    // Zweiter Slot wird zwischenzeitlich vergeben — von einer anderen Familie.
    buchen.buchen(
        new BuchungRequest(
            "Eltern Schmidt",
            "Kind Schmidt",
            "schmidt@example.com",
            List.of(new BuchungsWunsch(f.lehrauftrag(), second.id().value(), null))));

    assertThatThrownBy(() -> buchen.buchen(anfrage(f.lehrauftrag(), first, second)))
        .isInstanceOf(TerminVergebenException.class);

    // Kronjuwel: der bereits verarbeitete erste Slot wurde zurückgerollt, keine Buchung übrig.
    assertThat(termine.load(first.id()).orElseThrow().isBuchbar())
        .as("erster Slot muss nach Rollback wieder buchbar sein")
        .isTrue();
    assertThat(alleBuchungen()).hasSize(1);
  }

  // Der Versionskonflikt am Root braucht echte Nebenläufigkeit und steht deshalb dort, wo er
  // entsteht: in TerminePersistenceAdapterTest. Hier ist nur die Übersetzung in
  // TerminBelegtException interessant, und die ist drei Zeilen im try/catch des Use Case.

  // --- Zeitkonflikt innerhalb eines Vorgangs ---
  // Die Regel selbst gehört in den Vorgang (ADR 0005), nicht ins Aggregat — deshalb steht sie
  // nur hier und nicht zusätzlich in TerminTest.

  @Test
  void buchen_zweiWuenscheZurSelbenUhrzeit_wirdAbgewiesen() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    Termin bergUmVierzehnUhr = termineVon(f.berg()).get(0);
    Termin adlerUmVierzehnUhr = termineVon(f.adler()).get(0);

    assertThatThrownBy(
            () ->
                buchen.buchen(
                    new BuchungRequest(
                        "Eltern Müller",
                        "Kind Müller",
                        "eltern.mueller@example.com",
                        List.of(
                            new BuchungsWunsch(
                                f.bergAuftrag(), bergUmVierzehnUhr.id().value(), null),
                            new BuchungsWunsch(
                                f.adlerAuftrag(), adlerUmVierzehnUhr.id().value(), null)))))
        .isInstanceOf(ZeitkonfliktException.class);

    assertThat(alleBuchungen()).isEmpty();
  }

  @Test
  void buchen_verschiedeneUhrzeiten_bleibtUnveraendert() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    Termin bergUmVierzehnUhr = termineVon(f.berg()).get(0);
    Termin adlerUmViertelNachVierzehn = termineVon(f.adler()).get(1);

    int gebucht =
        buchen.buchen(
            new BuchungRequest(
                "Eltern Müller",
                "Kind Müller",
                "eltern.mueller@example.com",
                List.of(
                    new BuchungsWunsch(f.bergAuftrag(), bergUmVierzehnUhr.id().value(), null),
                    new BuchungsWunsch(
                        f.adlerAuftrag(), adlerUmViertelNachVierzehn.id().value(), null))));

    assertThat(gebucht).isEqualTo(2);
    assertThat(alleBuchungen()).hasSize(2);
  }

  @Test
  void buchen_selbeUhrzeitInVerschiedenenVorgaengen_bleibtErlaubt() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    Termin bergUmVierzehnUhr = termineVon(f.berg()).get(0);
    Termin adlerUmVierzehnUhr = termineVon(f.adler()).get(0);
    book(f.bergAuftrag(), bergUmVierzehnUhr, "Eltern Müller", "Kind Müller", null);

    int gebucht =
        buchen.buchen(
            new BuchungRequest(
                "Eltern Schmidt",
                "Kind Schmidt",
                "schmidt@example.com",
                List.of(
                    new BuchungsWunsch(
                        f.adlerAuftrag(), adlerUmVierzehnUhr.id().value(), null))));

    assertThat(gebucht).isEqualTo(1);
    assertThat(alleBuchungen()).hasSize(2);
  }

  // --- Auswertung (Terminplan je Lehrkraft) ---

  /** Veröffentlichter Sprechtag, Klasse 5a mit zwei Lehrkräften (Adler < Berg alphabetisch). */
  private record AuswertungFixture(
      Sprechtag sprechtag,
      UUID klasse,
      UUID berg,
      UUID bergAuftrag,
      UUID adler,
      UUID adlerAuftrag) {}

  private AuswertungFixture publishedSprechtagWithTwoTeachers() {
    UUID klasse = persistKlasse("5a");
    UUID berg = persistLehrkraft("Anna", "Berg", "BER");
    UUID adler = persistLehrkraft("Carl", "Adler", "ADL");
    UUID bergAuftrag = persistLehrauftrag(berg, klasse, persistFach("Deutsch", "D"));
    UUID adlerAuftrag = persistLehrauftrag(adler, klasse, persistFach("Mathe", "M"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new AuswertungFixture(sprechtag, klasse, berg, bergAuftrag, adler, adlerAuftrag);
  }

  private void book(
      UUID auftrag, Termin termin, String eltern, String schueler, String notiz) {
    buchen.buchen(
        new BuchungRequest(
            eltern,
            schueler,
            "eltern@example.com",
            List.of(new BuchungsWunsch(auftrag, termin.id().value(), notiz))));
  }

  private LehrkraftPlan planOf(SprechtagAuswertung auswertung, UUID lehrkraft) {
    return auswertung.plans().stream()
        .filter(plan -> plan.lehrkraftId().equals(lehrkraft))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void werteAus_returnsAllParticipatingTeachers_sortedByNachname() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.title()).isEqualTo("Frühling");
    assertThat(auswertung.date()).isEqualTo(DATE);
    assertThat(auswertung.plans())
        .extracting(LehrkraftPlan::displayName)
        .containsExactly("Carl Adler", "Anna Berg");
  }

  @Test
  void werteAus_teacherWithoutBooking_hasZeroCountAndEmptyZeilen() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    book(f.bergAuftrag(), termineVon(f.berg()).get(0), "Eltern A", "Kind A", "n");

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan adler = planOf(auswertung, f.adler());
    assertThat(adler.count()).isZero();
    assertThat(adler.rows()).isEmpty();
  }

  @Test
  void werteAus_cancelledBookingsExcluded_activeIncluded() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    List<Termin> bergSlots = termineVon(f.berg());
    book(f.bergAuftrag(), bergSlots.get(0), "Eltern A", "Kind A", "n1");
    book(f.bergAuftrag(), bergSlots.get(1), "Eltern B", "Kind B", "n2");
    storniere(buchung -> buchung.familie().schuelerName().equals("Kind A"));

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan berg = planOf(auswertung, f.berg());
    assertThat(berg.count()).isEqualTo(1);
    assertThat(berg.rows()).extracting(BuchungRow::schuelerName).containsExactly("Kind B");
  }

  @Test
  void werteAus_zeileFields_areMappedCorrectly() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    Termin slot = termineVon(f.berg()).get(0); // 14:00
    book(f.bergAuftrag(), slot, "Eltern Müller", "Lukas Müller", "Leistung besprechen");

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    BuchungRow zeile = planOf(auswertung, f.berg()).rows().get(0);
    assertThat(zeile.startTime()).isEqualTo(LocalTime.of(14, 0));
    assertThat(zeile.schuelerName()).isEqualTo("Lukas Müller");
    assertThat(zeile.klasse()).isEqualTo("5a");
    assertThat(zeile.fach()).isEqualTo("Deutsch");
    assertThat(zeile.elternName()).isEqualTo("Eltern Müller");
    assertThat(zeile.notiz()).isEqualTo("Leistung besprechen");
  }

  @Test
  void werteAus_bleibtStabil_wennDerLehrauftragVerschwindet() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    book(f.bergAuftrag(), termineVon(f.berg()).get(0), "Eltern Müller", "Lukas Müller", "n");
    // Der kommende Import lässt Lehraufträge verschwinden; die Buchung hält ihren Stand selbst.
    jdbc.update("delete from lehrauftrag where id = ?", f.bergAuftrag());

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    BuchungRow zeile = planOf(auswertung, f.berg()).rows().get(0);
    assertThat(zeile.klasse()).isEqualTo("5a");
    assertThat(zeile.fach()).isEqualTo("Deutsch");
  }

  @Test
  void werteAus_notizErscheintNurBeiIhrerLehrkraft() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();

    // Ein Submit an beide Lehrkräfte — jeder Wunsch trägt seine eigene Notiz.
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "eltern@example.com",
            List.of(
                new BuchungsWunsch(
                    f.bergAuftrag(),
                    termineVon(f.berg()).get(0).id().value(),
                    "Nur für Berg"),
                new BuchungsWunsch(
                    f.adlerAuftrag(),
                    termineVon(f.adler()).get(1).id().value(),
                    "Nur für Adler"))));

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).rows())
        .extracting(BuchungRow::notiz)
        .containsExactly("Nur für Berg");
    assertThat(planOf(auswertung, f.adler()).rows())
        .extracting(BuchungRow::notiz)
        .containsExactly("Nur für Adler");
  }

  @Test
  void werteAus_bookingsPerTeacher_sortedByStartzeit() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    List<Termin> slots = termineVon(f.berg());
    // Bewusst in verdrehter Reihenfolge buchen — die Auswertung muss chronologisch sortieren.
    book(f.bergAuftrag(), slots.get(2), "E3", "K3", "n"); // 14:30
    book(f.bergAuftrag(), slots.get(0), "E1", "K1", "n"); // 14:00
    book(f.bergAuftrag(), slots.get(1), "E2", "K2", "n"); // 14:15

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).rows())
        .extracting(BuchungRow::startTime)
        .containsExactly(LocalTime.of(14, 0), LocalTime.of(14, 15), LocalTime.of(14, 30));
  }

  @Test
  void werteAus_countPerTeacher_matchesActiveBookings() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    List<Termin> bergSlots = termineVon(f.berg());
    book(f.bergAuftrag(), bergSlots.get(0), "E1", "K1", "n");
    book(f.bergAuftrag(), bergSlots.get(1), "E2", "K2", "n");
    book(f.adlerAuftrag(), termineVon(f.adler()).get(0), "E3", "K3", "n");

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).count()).isEqualTo(2);
    assertThat(planOf(auswertung, f.adler()).count()).isEqualTo(1);
  }

  @Test
  void werteAus_entfalleneAnzahl_zaehltNurEntfalleneTermineDieserLehrkraft() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    List<Termin> bergSlots = termineVon(f.berg());
    entfallenLassen.recordAusfall(
        List.of(bergSlots.get(0).id().value(), bergSlots.get(1).id().value()));

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).entfallenCount()).isEqualTo(2);
    assertThat(planOf(auswertung, f.adler()).entfallenCount()).isZero();
  }

  @Test
  void werteAus_ganztagsAusfall_lehrkraftBleibtSichtbarMitHinweisUndOhneBuchung() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    List<Termin> bergSlots = termineVon(f.berg());
    book(f.bergAuftrag(), bergSlots.get(0), "Eltern A", "Kind A", "n");
    entfallenLassen.recordAusfall(bergSlots.stream().map(t -> t.id().value()).toList());

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    LehrkraftPlan berg = planOf(auswertung, f.berg());
    assertThat(berg.count()).isZero();
    assertThat(berg.rows()).isEmpty();
    assertThat(berg.entfallenCount()).isEqualTo(bergSlots.size());
  }

  @Test
  void werteAus_lehrkraftOhneLehrauftrag_bekommtHinweisEbenso() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();
    Termin gebucht = termineVon(f.berg()).get(0);
    Termin entfallen = termineVon(f.berg()).get(1);
    book(f.bergAuftrag(), gebucht, "Eltern Müller", "Lukas Müller", "n");
    entfallenLassen.recordAusfall(List.of(entfallen.id().value()));
    // Der kommende Import lässt Lehraufträge verschwinden; die Auswertung bleibt trotzdem stabil.
    jdbc.update("delete from lehrauftrag where id = ?", f.bergAuftrag());

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(planOf(auswertung, f.berg()).entfallenCount()).isEqualTo(1);
  }

  @Test
  void werteAus_sprechtagWithoutAnyBooking_returnsAllTeachersWithZero() {
    AuswertungFixture f = publishedSprechtagWithTwoTeachers();

    SprechtagAuswertung auswertung =
        auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow();

    assertThat(auswertung.plans()).hasSize(2);
    assertThat(auswertung.plans())
        .allSatisfy(
            plan -> {
              assertThat(plan.count()).isZero();
              assertThat(plan.rows()).isEmpty();
            });
  }

  @Test
  void werteAus_unknownSprechtag_returnsEmpty() {
    assertThat(auswerten.viewAuswertung(UUID.randomUUID())).isEmpty();
  }

  @Test
  void buchen_terminAndLehrauftragDifferentTeacher_throwsIllegalArgument() {
    Fixture f = publishedSprechtag();
    // Zweite Lehrkraft mit eigenem Lehrauftrag (aber ohne materialisierte Termine).
    UUID anderer = persistLehrkraft("Bob", "Klein", "KLE");
    UUID fremderAuftrag = persistLehrauftrag(anderer, f.klasse(), persistFach("Mathe", "M"));
    Termin terminVonLehrer1 = alleTermine().get(0);

    assertThatThrownBy(() -> buchen.buchen(anfrage(fremderAuftrag, terminVonLehrer1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(alleBuchungen()).isEmpty();
  }
}
