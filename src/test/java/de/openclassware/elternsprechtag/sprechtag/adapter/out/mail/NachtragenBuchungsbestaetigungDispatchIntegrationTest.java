package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenWunsch;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
 * The same Buchungsbestätigung seam as {@link BuchungsbestaetigungDispatchIntegrationTest}, here
 * triggered through the Nachtragen of the Organizer: {@code Nachtragen#nachtragen} publishes the
 * same bundled {@code BuchungenConfirmed} domain event as {@code Buchen#buchen}, because both run
 * through {@code BuchungsvorgangService} — the dispatch listener does not know the difference.
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  NachtragenBuchungsbestaetigungDispatchIntegrationTest.SyncAsyncConfig.class
})
class NachtragenBuchungsbestaetigungDispatchIntegrationTest extends AbstractServiceTest {

  private static final LocalDate DATE = LocalDate.of(2026, 7, 20);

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

  private void nachtragen(UUID lehrauftrag, String email, String notiz, Termin... termine) {
    nachtragen.nachtragen(
        new NachtragenRequest(
            "Elke Elternteil",
            "Karl Kind",
            email,
            Arrays.stream(termine)
                .map(t -> new NachtragenWunsch(lehrauftrag, t.id().value(), notiz))
                .toList()));
  }

  @Test
  void singleNachtragen_afterCommit_sendsOneBuchungsbestaetigung() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    nachtragen(f.lehrauftrag(), "eltern@example.com", "Bitte pünktlich", allTermine().get(0));

    assertThat(sender.received).hasSize(1);
    Message message = sender.received.get(0);
    assertThat(message.empfaenger()).isEqualTo("eltern@example.com");
    assertThat(message.subject()).contains("Frühling", "20. Juli 2026");
    assertThat(message.text())
        .contains("14:00", "Anna Berg", "Deutsch", "Karl Kind", "5a", "Aula", "Bitte pünktlich");
  }

  @Test
  void fourTermineInOneNachtragen_yieldExactlyOneBuchungsbestaetigung() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    List<Termin> slots = allTermine();

    nachtragen(
        f.lehrauftrag(), "eltern@example.com", null, slots.get(0), slots.get(1), slots.get(2),
        slots.get(3));

    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).contains("14:00", "14:15", "14:30", "14:45");
  }

  @Test
  void rollback_sendsNoMail() {
    Fixture f = veroeffentlichterSprechtag("Aula");
    Termin slot = allTermine().get(0);
    nachtragen(f.lehrauftrag(), "erste@example.com", null, slot);
    sender.reset();

    assertThatThrownBy(() -> nachtragen(f.lehrauftrag(), "zweite@example.com", null, slot))
        .isInstanceOf(TerminVergebenException.class);

    assertThat(sender.attempted).isEmpty();
    assertThat(sender.received).isEmpty();
  }
}
