package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.UmbuchenRequest;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * End-to-end of the Buchungsbestätigung seam: a submit of the Eltern through {@link
 * de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen#buchen} triggers the
 * dispatch of exactly one Buchungsbestätigung mail after the commit. Driven through the service,
 * observed at the {@link BenachrichtigungSender} port — event classes, listener wiring and the
 * internal division of the services deliberately stay unknown to the test. The {@code @Async}
 * executor is a {@link SyncTaskExecutor}, so that the {@code AFTER_COMMIT} processing can be
 * observed without timing.
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  BuchungsbestaetigungDispatchIntegrationTest.SyncAsyncConfig.class
})
class BuchungsbestaetigungDispatchIntegrationTest extends AbstractServiceTest {

  // In the future: the Zugangs-Link accepts Buchungen only until the Anmeldeschluss (Issue #122).
  private static final LocalDate DATE = LocalDate.of(2099, 7, 20);

  @TestConfiguration
  @EnableAsync
  static class SyncAsyncConfig implements AsyncConfigurer {
    @Override
    public Executor getAsyncExecutor() {
      return new SyncTaskExecutor();
    }
  }

  @Autowired private FakeBenachrichtigungSender sender;

  @BeforeEach
  void resetSender() {
    sender.reset();
  }

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  private Fixture veroeffentlichterSprechtag(String location) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID fach = persistFach("Deutsch", "D");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, fach);
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling", location, DATE, LocalTime.of(14, 0), LocalTime.of(15, 0), 15,
            SprechtagStatus.ENTWURF, klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  private void buchen(UUID lehrauftrag, String email, String notiz, Termin... termine) {
    buchen.buchen(
        new BuchungRequest(
            "Elke Elternteil",
            "Karl Kind",
            email,
            Arrays.stream(termine)
                .map(t -> new BuchungsWunsch(lehrauftrag, t.id().value(), notiz))
                .toList()));
  }

  @Test
  void singleBuchung_afterCommit_sendsOneBuchungsbestaetigung() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    buchen(f.lehrauftrag(), "eltern@example.com", "Bitte pünktlich", allTermine().get(0));

    assertThat(sender.received).hasSize(1);
    Message message = sender.received.get(0);
    assertThat(message.empfaenger()).isEqualTo("eltern@example.com");
    assertThat(message.subject()).contains("Frühling", "20. Juli 2099");
    assertThat(message.text())
        .contains(
            "14:00", "Anna Berg", "Deutsch", "Karl Kind", "5a", "Aula", "Bitte pünktlich",
            "Gesamtschule Lindenhof");
  }

  @Test
  void multipleSlots_inOneSubmit_sendOneChronologicalBuchungsbestaetigung() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();
    // Deliberately wished for in reverse order — the mail has to list chronologically nevertheless.
    buchen(f.lehrauftrag(), "eltern@example.com", null, slots.get(2), slots.get(0));

    assertThat(sender.received).hasSize(1);
    String text = sender.received.get(0).text();
    assertThat(text).contains("14:00", "14:30");
    assertThat(text.indexOf("14:00")).isLessThan(text.indexOf("14:30"));
  }

  @Test
  void fourTermineInOneSubmit_yieldExactlyOneBuchungsbestaetigung() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();

    buchen(
        f.lehrauftrag(),
        "eltern@example.com",
        null,
        slots.get(0),
        slots.get(1),
        slots.get(2),
        slots.get(3));

    // The point of the bundling: four aggregates raise four domain events, the use case makes one
    // Buchungsvorgang out of them — and the Familie gets one mail, not four.
    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).contains("14:00", "14:15", "14:30", "14:45");
  }

  @Test
  void twoSubmits_sameAddress_sendTwoBuchungsbestaetigungenEachWithOwnSlots() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "eltern@example.com", null, slots.get(0));
    buchen(f.lehrauftrag(), "eltern@example.com", null, slots.get(3));

    assertThat(sender.received).hasSize(2);
    assertThat(sender.received.get(0).text()).contains("14:00").doesNotContain("14:45");
    assertThat(sender.received.get(1).text()).contains("14:45").doesNotContain("14:00");
  }

  @Test
  void withoutLocation_noEmptyLocationLine() {
    Fixture f = veroeffentlichterSprechtag(null);
    buchen(f.lehrauftrag(), "eltern@example.com", null, allTermine().get(0));

    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).doesNotContain("Ort:");
  }

  @Test
  void withSchulkontakt_appearsAsOwnParagraph() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    buchen(f.lehrauftrag(), "eltern@example.com", null, allTermine().get(0));

    String text = sender.received.get(0).text();
    // A labeled paragraph of its own between notice and closing.
    assertThat(text).contains("\n\nSo erreichen Sie die Schule:\n" + SCHULKONTAKT + "\n\n");
  }

  @Test
  void withoutNotiz_noNotizLineAtAll() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    buchen(f.lehrauftrag(), "eltern@example.com", "   ", allTermine().get(0));

    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).doesNotContain("Notiz");
  }

  @Test
  void notizBelongsToItsTermin_indentedUnderIt() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();
    // Two Termine, only the second carries a Notiz.
    buchen.buchen(
        new BuchungRequest(
            "Elke Elternteil",
            "Karl Kind",
            "eltern@example.com",
            List.of(
                new BuchungsWunsch(f.lehrauftrag(), slots.get(0).id().value(), null),
                new BuchungsWunsch(
                    f.lehrauftrag(), slots.get(1).id().value(), "Bitte über Mathe sprechen"))));

    assertThat(sender.received).hasSize(1);
    String text = sender.received.get(0).text();
    // The Termin without a Notiz stays on one line, the Notiz stands indented under its Termin.
    assertThat(text)
        .contains(
            "- 14:00 Uhr, Anna Berg (Deutsch)\n"
                + "- 14:15 Uhr, Anna Berg (Deutsch)\n"
                + "  Notiz: Bitte über Mathe sprechen\n");
  }

  @Test
  void buchungStands_evenWhenSendFails() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    sender.failsFor.add("eltern@example.com");

    buchen(f.lehrauftrag(), "eltern@example.com", null, allTermine().get(0));

    // The sending was attempted, the delivery failed — the Buchung stands nevertheless.
    assertThat(sender.attempted).hasSize(1);
    assertThat(sender.received).isEmpty();
    assertThat(allBuchungen()).hasSize(1);
  }

  @Test
  void failedBuchen_onVergebenerSlot_triggersNoSend() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    Termin slot = allTermine().get(0);
    buchen(f.lehrauftrag(), "erste@example.com", null, slot);
    sender.reset();

    assertThatThrownBy(() -> buchen(f.lehrauftrag(), "zweite@example.com", null, slot))
        .isInstanceOf(TerminVergebenException.class);

    assertThat(sender.attempted).isEmpty();
  }

  @Test
  void submitWithoutSlots_triggersNoSend() {
    veroeffentlichterSprechtag("Aula");

    buchen.buchen(
        new BuchungRequest("Elke", "Karl", "eltern@example.com", List.of()));

    assertThat(sender.attempted).isEmpty();
  }

  @Test
  void umbuchen_afterCommit_sendsOneBuchungsbestaetigungWithChangedIntroAndOnlyTheNewTermin() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "eltern@example.com", null, slots.get(0));
    UUID oldBuchung =
        termine.load(slots.get(0).id()).orElseThrow().activeBuchung().orElseThrow().id().value();
    sender.reset();

    umbuchen.umbuchen(new UmbuchenRequest(oldBuchung, slots.get(2).id().value()));

    // Exactly one mail for the Umbuchen operation, not the previous acknowledgement of receipt:
    // whoever had several Termine should not believe the others were gone.
    assertThat(sender.received).hasSize(1);
    String text = sender.received.get(0).text();
    assertThat(text).contains("Einer Ihrer Termine wurde verschoben");
    assertThat(text).doesNotContain("Ihre Buchung ist eingegangen");
    assertThat(text).contains("14:30").doesNotContain("14:00");
  }

  @Test
  void umbuchen_onVergebenerSlot_triggersNoSend() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "erste@example.com", null, slots.get(0));
    buchen(f.lehrauftrag(), "zweite@example.com", null, slots.get(1));
    UUID oldBuchung =
        termine.load(slots.get(0).id()).orElseThrow().activeBuchung().orElseThrow().id().value();
    sender.reset();

    assertThatThrownBy(
            () ->
                umbuchen.umbuchen(new UmbuchenRequest(oldBuchung, slots.get(1).id().value())))
        .isInstanceOf(TerminVergebenException.class);

    assertThat(sender.attempted).isEmpty();
  }
}
