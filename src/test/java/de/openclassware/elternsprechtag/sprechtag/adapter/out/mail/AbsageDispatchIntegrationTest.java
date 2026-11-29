package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import java.time.LocalDate;
import java.time.LocalTime;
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
 * End-to-end of the Absage seam: the Absage ({@code VEROEFFENTLICHT -> ABGESAGT}) triggers the
 * dispatch through the domain event. The {@code @Async} executor is a {@link SyncTaskExecutor}
 * here, so that the {@code AFTER_COMMIT} processing runs deterministically (in the same thread,
 * without timing) — what is checked is the observable result at the fake sender, not the event
 * mechanics.
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  AbsageDispatchIntegrationTest.SyncAsyncConfig.class
})
class AbsageDispatchIntegrationTest extends AbstractServiceTest {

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
    return new Fixture(sprechtag, lehrauftrag);
  }

  private void buchen(UUID lehrauftrag, Termin termin, String email) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern " + email,
            "Kind " + email,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), "n"))));
  }

  @Test
  void absage_afterCommit_notifiesActiveBuchungen() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "a@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "b@example.com");
    // The Buchungsbestätigung mails of the Buchungen are not the subject of this test.
    sender.reset();

    absagen.absagen(f.sprechtag().id().value());

    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactlyInAnyOrder("a@example.com", "b@example.com");
    // Across the whole seam every message carries the finished Absage mail.
    assertThat(sender.received)
        .allSatisfy(
            message -> {
              assertThat(message.subject())
                  .isEqualTo("Sprechtag „Frühling“ am 20. Juli 2099 abgesagt");
              assertThat(message.text())
                  .contains("Frühling", "20. Juli 2099", "Gesamtschule Lindenhof");
            });
  }

  @Test
  void absage_withoutBuchungen_sendsNothingAndStands() {
    Fixture f = veroeffentlichterSprechtag();

    absagen.absagen(f.sprechtag().id().value());

    assertThat(sender.received).isEmpty();
    assertThat(loadSprechtag(f.sprechtag().id().value()).status())
        .isEqualTo(SprechtagStatus.ABGESAGT);
  }

  @Test
  void absage_stands_evenWhenSendFails() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), slots.get(0), "fehlerhaft@example.com");
    buchen(f.lehrauftrag(), slots.get(1), "ok@example.com");
    sender.reset();
    sender.failsFor.add("fehlerhaft@example.com");

    absagen.absagen(f.sprechtag().id().value());

    // The Absage is committed and stays, the error at one address does not stop the others.
    assertThat(loadSprechtag(f.sprechtag().id().value()).status())
        .isEqualTo(SprechtagStatus.ABGESAGT);
    assertThat(sender.received)
        .extracting(Message::empfaenger)
        .containsExactly("ok@example.com");
  }

  @Test
  void abschlussByTheDailyRun_triggersNoSend() {
    Fixture f = veroeffentlichterSprechtag();
    buchen(f.lehrauftrag(), allTermine().get(0), "eltern@example.com");
    sender.reset();

    abschliessen.abschliessenAllPast();

    assertThat(sender.received).isEmpty();
  }
}
