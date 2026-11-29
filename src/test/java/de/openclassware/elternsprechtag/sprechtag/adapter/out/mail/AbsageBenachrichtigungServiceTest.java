package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@ServiceTest
@Import({SprechtagContextTestConfig.Core.class, MailDispatchTestConfig.class})
class AbsageBenachrichtigungServiceTest extends AbstractServiceTest {

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  @Autowired private AbsageBenachrichtigungService absageBenachrichtigungService;
  @Autowired private FakeBenachrichtigungSender sender;

  @BeforeEach
  void resetSender() {
    sender.reset();
  }

  /** A veröffentlichter Sprechtag with one Lehrkraft (4 created Slots). */
  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag, UUID lehrkraft) {}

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
    return new Fixture(sprechtag, lehrauftrag, lehrkraft);
  }

  /** Makes a Buchung for a Slot with the given email of the Eltern. */
  private void buchen(UUID lehrauftrag, Termin termin, String email) {
    buchenFor(lehrauftrag, termin, "Kind " + email, email);
  }

  /** Makes a Buchung for a Slot for this Schüler at this address. */
  private void buchenFor(UUID lehrauftrag, Termin termin, String schuelerName, String email) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern " + email,
            schuelerName,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), "n"))));
  }

  @Test
  void send_activeBuchungen_yieldOneEmpfaengerEach() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "a@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "b@example.com");

    absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactlyInAnyOrder("a@example.com", "b@example.com");
  }

  @Test
  void send_sameSchuelerMultipleBuchungen_dedupedToOne() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    // The same Schüler at two Slots — may create only one Benachrichtigung.
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Kind Müller",
            "mueller@example.com",
            List.of(
                new BuchungsWunsch(f.lehrauftrag(), slots.get(0).id().value(), "n"),
                new BuchungsWunsch(f.lehrauftrag(), slots.get(1).id().value(), "n"))));

    List<Dispatch> dispatches = absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactly("mueller@example.com");
    // Issue #110: the one message carries both Buchungen — its result holds for each of them.
    assertThat(dispatches).singleElement().satisfies(
        dispatch -> {
          assertThat(dispatch.buchungen())
              .containsExactlyInAnyOrderElementsOf(
                  allBuchungen().stream().map(Buchung::id).toList());
          assertThat(dispatch.result()).isEqualTo(ZustellungResult.ABGESCHICKT);
        });
  }

  /**
   * Issue #148, ADR 0007: three Familien without an address of their own at the
   * Stellvertreteradresse — the school office gets one Absage per Schüler with name, Klasse and
   * Termine and can call individually.
   */
  @Test
  void send_stellvertreteradresse_oneAbsagePerSchuelerWithNameAndTermine() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    String schoolEmail = "sekretariat@schule.example";
    buchenFor(f.lehrauftrag(), slots.get(0), "Lena Müller", schoolEmail);
    buchenFor(f.lehrauftrag(), slots.get(1), "Ben Yilmaz", schoolEmail);
    buchenFor(f.lehrauftrag(), slots.get(2), "Clara Nowak", schoolEmail);

    List<Dispatch> dispatches = absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsOnly(schoolEmail)
        .hasSize(3);
    assertThat(sender.received)
        .extracting(Message::text)
        .anySatisfy(
            text ->
                assertThat(text)
                    .contains("Kind: Lena Müller (Klasse 5a)", "- 14:00 Uhr, Anna Berg (Deutsch)")
                    .doesNotContain("Ben Yilmaz", "Clara Nowak"))
        .anySatisfy(
            text ->
                assertThat(text)
                    .contains("Kind: Ben Yilmaz (Klasse 5a)", "- 14:15 Uhr")
                    .doesNotContain("Lena Müller", "Clara Nowak"))
        .anySatisfy(
            text ->
                assertThat(text)
                    .contains("Kind: Clara Nowak (Klasse 5a)", "- 14:30 Uhr")
                    .doesNotContain("Lena Müller", "Ben Yilmaz"));
    // Issue #110: every message carries exactly the Buchung of its Schüler.
    assertThat(dispatches).hasSize(3).allSatisfy(n -> assertThat(n.buchungen()).hasSize(1));
  }

  @Test
  void send_stornierteBuchungenExcluded_activeIncluded() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "aktiv@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "storniert@example.com");
    stornieren(b -> b.familie().email().equals("storniert@example.com"));

    absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactly("aktiv@example.com");
  }

  @Test
  void send_message_carriesSubjectAndText() {
    Fixture f = veroeffentlichterSprechtag();
    buchen(f.lehrauftrag(), allTermine().get(0), "eltern@example.com");

    absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received).hasSize(1);
    Message message = sender.received.get(0);
    assertThat(message.empfaenger()).isEqualTo("eltern@example.com");
    // Title and date (formatted centrally) in the subject, name of the school as sender line in the
    // text.
    assertThat(message.subject()).isEqualTo("Sprechtag „Frühling“ am 20. Juli 2099 abgesagt");
    assertThat(message.text())
        .isEqualTo(
            """
            Guten Tag,

            der Sprechtag „Frühling“ am 20. Juli 2099 muss leider abgesagt werden.

            Kind: Kind eltern@example.com (Klasse 5a)

            Entfallende Termine:
            - 14:00 Uhr, Anna Berg (Deutsch)

            So erreichen Sie die Schule:
            Sekretariat, Tel. 0123 456789

            Mit freundlichen Grüßen
            Gesamtschule Lindenhof""");
  }


  @Test
  void send_sprechtagWithoutActiveBuchung_sendsNothing() {
    Fixture f = veroeffentlichterSprechtag();

    absageBenachrichtigungService.send(f.sprechtag().id());

    assertThat(sender.received).isEmpty();
  }

  @Test
  void send_unknownSprechtag_sendsNothingAndDoesNotThrow() {
    assertThatCode(() -> absageBenachrichtigungService.send(SprechtagId.generate()))
        .doesNotThrowAnyException();
    assertThat(sender.received).isEmpty();
  }

  @Test
  void send_senderFailsForOneAddress_othersStillDelivered() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "fehlerhaft@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "ok@example.com");
    sender.failsFor.add("fehlerhaft@example.com");

    List<Dispatch> dispatches = absageBenachrichtigungService.send(f.sprechtag().id());

    // The error at the first address does not stop the dispatch to the others.
    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactly("ok@example.com");
    // Issue #110: the failure does not stay in the log, it comes back as a result.
    assertThat(dispatches)
        .extracting(Dispatch::buchungen, Dispatch::result)
        .containsExactlyInAnyOrder(
            tuple(List.of(buchungOf("fehlerhaft@example.com")), ZustellungResult.FEHLGESCHLAGEN),
            tuple(List.of(buchungOf("ok@example.com")), ZustellungResult.ABGESCHICKT));
  }

  private BuchungId buchungOf(String email) {
    return allBuchungen().stream()
        .filter(b -> b.familie().email().equals(email))
        .map(Buchung::id)
        .findFirst()
        .orElseThrow();
  }
}
