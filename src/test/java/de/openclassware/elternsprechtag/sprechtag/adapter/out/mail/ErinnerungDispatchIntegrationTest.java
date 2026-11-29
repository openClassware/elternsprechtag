package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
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
 * End-to-end of the Erinnerung seam (Issue #107): a run of the Erinnerung scheduler triggers the
 * dispatch after the commit. Driven through {@code sendErinnerungen.sendErinnerungen()}, observed
 * at the {@link BenachrichtigungSender} port — event class, listener wiring and the internal
 * grouping by Familie deliberately stay unknown to the test. The {@code @Async} executor is a
 * {@link SyncTaskExecutor}, so that the {@code AFTER_COMMIT} processing can be observed without
 * timing.
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  ErinnerungDispatchIntegrationTest.SyncAsyncConfig.class
})
class ErinnerungDispatchIntegrationTest extends AbstractServiceTest {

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

  private Fixture veroeffentlichterSprechtag(
      String location, LocalDate date, ErinnerungLeadTime leadTime) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            location,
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

  private void buchen(UUID lehrauftrag, String email, Termin... termine) {
    buchen(lehrauftrag, "Karl Kind", email, termine);
  }

  private void buchen(UUID lehrauftrag, String schuelerName, String email, Termin... termine) {
    buchen.buchen(
        new BuchungRequest(
            "Elke Elternteil",
            schuelerName,
            email,
            Arrays.stream(termine)
                .map(t -> new BuchungsWunsch(lehrauftrag, t.id().value(), null))
                .toList()));
  }

  @Test
  void dueBuchung_afterCommit_sendsOneErinnerung() {
    Fixture f =
        veroeffentlichterSprechtag("Aula", LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), "eltern@example.com", allTermine().get(0));
    sender.reset();

    sendErinnerungen.sendErinnerungen();

    assertThat(sender.received).hasSize(1);
    Message message = sender.received.get(0);
    assertThat(message.empfaenger()).isEqualTo("eltern@example.com");
    assertThat(message.subject()).contains("Frühling");
    assertThat(message.text())
        .contains("14:00", "Anna Berg", "Deutsch", "Karl Kind", "5a", "Aula", "Gesamtschule Lindenhof");
  }

  @Test
  void twoTermineOfTheSameFamilie_yieldExactlyOneErinnerung() {
    Fixture f =
        veroeffentlichterSprechtag("Aula", LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "eltern@example.com", slots.get(0), slots.get(1));
    sender.reset();

    sendErinnerungen.sendErinnerungen();

    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).contains("14:00", "14:15");
  }

  /** ADR 0007: siblings or Familien at the Stellvertreteradresse each get a mail of their own. */
  @Test
  void twoSchuelerAtOneAddress_yieldOneErinnerungPerSchueler() {
    Fixture f =
        veroeffentlichterSprechtag("Aula", LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "Lena Müller", "sekretariat@schule.example", slots.get(0));
    buchen(f.lehrauftrag(), "Ben Yilmaz", "sekretariat@schule.example", slots.get(1));
    sender.reset();

    sendErinnerungen.sendErinnerungen();

    assertThat(sender.received).hasSize(2);
    assertThat(sender.received.get(0).text())
        .contains("Kind: Lena Müller (Klasse 5a)", "14:00")
        .doesNotContain("Ben Yilmaz", "14:15");
    assertThat(sender.received.get(1).text())
        .contains("Kind: Ben Yilmaz (Klasse 5a)", "14:15")
        .doesNotContain("Lena Müller", "14:00");
  }

  @Test
  void buchungNotYetDue_sendsNothing() {
    Fixture f =
        veroeffentlichterSprechtag(
            "Aula", LocalDate.now().plusDays(2), ErinnerungLeadTime.DREI_TAGE);
    buchen(f.lehrauftrag(), "eltern@example.com", allTermine().get(0));
    sender.reset();

    sendErinnerungen.sendErinnerungen();

    assertThat(sender.attempted).isEmpty();
  }

  @Test
  void secondRun_doesNotRemindTheSameBuchungAgain() {
    Fixture f =
        veroeffentlichterSprechtag("Aula", LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buchen(f.lehrauftrag(), "eltern@example.com", allTermine().get(0));
    sendErinnerungen.sendErinnerungen();
    sender.reset();

    sendErinnerungen.sendErinnerungen();

    assertThat(sender.attempted).isEmpty();
  }
}
