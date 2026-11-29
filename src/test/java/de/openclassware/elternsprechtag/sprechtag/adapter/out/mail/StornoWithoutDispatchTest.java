package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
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
 * The Storno stays silent — observed, not claimed.
 *
 * <p>Both dispatch seams are wired and the {@code @Async} executor is synchronous; if any message
 * came after the commit, it would stand at the fake sender. The reason for a Storno is practically
 * always the call of the Familie: with a typo in the address a mail would go to a third party once
 * more, with a request for deletion it would be absurd (`ABDECKUNG.md`, Phase 3; ADR 0002).
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  StornoWithoutDispatchTest.SyncAsyncConfig.class
})
class StornoWithoutDispatchTest extends AbstractServiceTest {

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

  @Test
  void stornieren_sendsNothing() {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            DATE,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    Termin termin = allTermine().get(0);
    buchen.buchen(
        new BuchungRequest(
            "Eltern Müller",
            "Lukas Müller",
            "eltern.mueller@example.com",
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
    // The Buchungsbestätigung mail of the Buchung is not the subject of this test.
    sender.reset();
    UUID buchung =
        termine.load(termin.id()).orElseThrow().activeBuchung().orElseThrow().id().value();

    stornieren.stornieren(buchung, false);

    assertThat(sender.attempted).isEmpty();
    assertThat(sender.received).isEmpty();
  }
}
