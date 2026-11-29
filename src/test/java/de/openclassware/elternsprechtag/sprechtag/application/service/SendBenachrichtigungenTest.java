package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.FakeBenachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.NotReached;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * The state of the Zustellung (Issue #110) along the whole way: an operation is committed, its
 * domain event triggers the dispatch after the commit, the use case records the outcome — and
 * Auswertung as well as overview show whom the message did not reach.
 *
 * <p>The dispatch itself is the {@link FakeBenachrichtigungen test double}: it bundles per address
 * and Schüler like the real one and lets individual addresses fail. Nothing is worded here; that is
 * checked by the dispatch tests under {@code adapter.out.mail}. The finer rules of the list
 * (Storno, Anonymisierung, replacing) stand in the persistence test of the read side.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
class SendBenachrichtigungenTest extends AbstractServiceTest {

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  @Autowired private FakeBenachrichtigungen benachrichtigungen;

  @BeforeEach
  void resetBenachrichtigungen() {
    benachrichtigungen.reset();
  }

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  private Fixture veroeffentlichterSprechtag(LocalDate date, ErinnerungLeadTime leadTime) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            null,
            date,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            leadTime,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  private Fixture veroeffentlichterSprechtag() {
    return veroeffentlichterSprechtag(DATE, ErinnerungLeadTime.KEINE);
  }

  private void buchen(UUID lehrauftrag, Termin termin, String schueler, String email) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern " + schueler,
            schueler,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
  }

  private List<NotReached> notReached(Fixture f) {
    return viewAuswertung.viewAuswertung(f.sprechtag().id().value()).orElseThrow().notReached();
  }

  private int noticeInOverview(Fixture f) {
    return viewSprechtagOverview.all().stream()
        .filter(row -> row.id().equals(f.sprechtag().id().value()))
        .findFirst()
        .orElseThrow()
        .notReached();
  }

  @Test
  void failedBuchungsbestaetigung_isInTheAuswertung_andCountsInTheOverview() {
    Fixture f = veroeffentlichterSprechtag();
    benachrichtigungen.failsFor.add("mueler@exmaple.com");

    buchen(f.lehrauftrag(), allTermine().get(0), "Lena Müller", "mueler@exmaple.com");

    assertThat(notReached(f))
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.type()).isEqualTo(MailType.BESTAETIGUNG);
              assertThat(entry.email()).isEqualTo("mueler@exmaple.com");
              assertThat(entry.schuelerName()).isEqualTo("Lena Müller");
              assertThat(entry.klasse()).isEqualTo("5a");
              assertThat(entry.elternNames()).containsExactly("Eltern Lena Müller");
            });
    assertThat(noticeInOverview(f)).isEqualTo(1);
  }

  @Test
  void abgeschickteBuchungsbestaetigung_leavesNoEntry() {
    Fixture f = veroeffentlichterSprechtag();

    buchen(f.lehrauftrag(), allTermine().get(0), "Lena Müller", "mueller@example.com");

    assertThat(notReached(f)).isEmpty();
    assertThat(noticeInOverview(f)).isZero();
  }

  @Test
  void failedAbsage_toASharedAddress_isOneEntryPerSchueler() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "Lena Müller", "mueller@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "Tom Müller", "mueller@example.com");
    buchen(f.lehrauftrag(), slots.get(2), "Kai Schmidt", "schmidt@example.com");
    benachrichtigungen.failsFor.add("mueller@example.com");

    absagen.absagen(f.sprechtag().id().value());

    assertThat(notReached(f))
        .extracting(NotReached::type, NotReached::schuelerName)
        .containsExactly(
            tuple(MailType.ABSAGE, "Lena Müller"), tuple(MailType.ABSAGE, "Tom Müller"));
    assertThat(noticeInOverview(f)).isEqualTo(2);
  }

  @Test
  void failedAusfallMessage_staysVisible_althoughTheBuchungIsEntfallen() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), termin, "Lena Müller", "mueller@example.com");
    benachrichtigungen.failsFor.add("mueller@example.com");

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(notReached(f)).extracting(NotReached::type).containsExactly(MailType.AUSFALL);
  }

  @Test
  void entfernteAngaben_takeTheEntryOffTheList() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), termin, "Lena Müller", "mueller@example.com");
    benachrichtigungen.failsFor.add("mueller@example.com");
    recordAusfall.recordAusfall(List.of(termin.id().value()));
    Buchung entfallen = allBuchungen().get(0);

    angabenEntfernen.angabenEntfernen(entfallen.id().value());

    assertThat(notReached(f)).isEmpty();
  }

  /** The mark at the aggregate remains the protection against sending twice — on failure, too. */
  @Test
  void failedErinnerung_isInTheList_andIsNotRepeated() {
    Fixture f =
        veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), allTermine().get(0), "Lena Müller", "mueller@example.com");
    benachrichtigungen.failsFor.add("mueller@example.com");

    int reminded = sendErinnerungen.sendErinnerungen();
    int secondRun = sendErinnerungen.sendErinnerungen();

    assertThat(reminded).isEqualTo(1);
    assertThat(secondRun).isZero();
    assertThat(notReached(f)).extracting(NotReached::type).containsExactly(MailType.ERINNERUNG);
  }
}
