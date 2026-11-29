package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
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
 * End-to-end of the Ausfall seam (Issue #156): the bulk action "Lehrkraft fällt aus" triggers the
 * dispatch after the commit. Driven through {@code recordAusfall.recordAusfall(...)}, observed at
 * the {@link BenachrichtigungSender} port — event class, listener wiring and the internal grouping
 * by Familie deliberately stay unknown to the test. The {@code @Async} executor is a {@link
 * SyncTaskExecutor}, so that the {@code AFTER_COMMIT} processing can be observed without timing.
 */
@ServiceTest
@Import({
  SprechtagContextTestConfig.Core.class,
  SprechtagContextTestConfig.EventIngress.class,
  MailDispatchTestConfig.class,
  AusfallDispatchIntegrationTest.SyncAsyncConfig.class
})
class AusfallDispatchIntegrationTest extends AbstractServiceTest {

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
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            LocalDate.now().plusDays(7),
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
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
  void entfallenerTerminWithBuchung_afterCommit_sendsOneAusfallMail() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), "eltern@example.com", termin);
    sender.reset();

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(sender.received).hasSize(1);
    Message message = sender.received.get(0);
    assertThat(message.empfaenger()).isEqualTo("eltern@example.com");
    assertThat(message.subject()).contains("Frühling");
    assertThat(message.text())
        .contains("14:00", "Anna Berg", "Deutsch", "Karl Kind", "5a", "Gesamtschule Lindenhof");
  }

  /**
   * Issue #109: before the Anmeldeschluss the mail leads back into the Buchung through the
   * Zugangs-Link.
   */
  @Test
  void beforeAnmeldeschluss_theMailCarriesTheZugangsLink() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), "eltern@example.com", termin);
    sender.reset();

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    String link =
        "https://elternsprechtag.test/elternsprechtag/" + f.sprechtag().accessToken().value();
    assertThat(sender.received.get(0).text())
        .contains("selbst einen neuen Termin buchen:\n" + link + "\n\n")
        .contains(SCHULKONTAKT);
  }

  /**
   * Issue #109: after the Anmeldeschluss the link would lead to "Anmeldung beendet" — the mail
   * sticks to referring to the school.
   */
  @Test
  void afterAnmeldeschluss_theMailStaysWithoutLink() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    buchen(f.lehrauftrag(), "eltern@example.com", termin);
    Sprechtag loaded = loadSprechtag(f.sprechtag().id().value());
    loaded.changeAnmeldefrist(Anmeldefrist.ofDays(Anmeldefrist.MAX_DAYS));
    sprechtage.save(loaded);
    sender.reset();

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(sender.received.get(0).text())
        .doesNotContain("https://elternsprechtag.test", "neuen Termin buchen")
        .contains(SCHULKONTAKT);
  }

  @Test
  void twoTermineOfTheSameFamilie_yieldExactlyOneAusfallMail() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "eltern@example.com", slots.get(0), slots.get(1));
    sender.reset();

    recordAusfall.recordAusfall(List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(sender.received).hasSize(1);
    assertThat(sender.received.get(0).text()).contains("14:00", "14:15");
  }

  /** ADR 0007: siblings or Familien at the Stellvertreteradresse each get a mail of their own. */
  @Test
  void twoSchuelerAtOneAddress_yieldOneAusfallMailPerSchueler() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "Lena Müller", "sekretariat@schule.example", slots.get(0));
    buchen(f.lehrauftrag(), "Ben Yilmaz", "sekretariat@schule.example", slots.get(1));
    sender.reset();

    recordAusfall.recordAusfall(List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(sender.received).hasSize(2);
    assertThat(sender.received.get(0).text())
        .contains("Kind: Lena Müller (Klasse 5a)", "14:00")
        .doesNotContain("Ben Yilmaz", "14:15");
    assertThat(sender.received.get(1).text())
        .contains("Kind: Ben Yilmaz (Klasse 5a)", "14:15")
        .doesNotContain("Lena Müller", "14:00");
  }

  @Test
  void entfallenerTerminWithoutBuchung_sendsNothing() {
    veroeffentlichterSprechtag();
    Termin termin = allTermine().get(0);
    sender.reset();

    recordAusfall.recordAusfall(List.of(termin.id().value()));

    assertThat(sender.attempted).isEmpty();
  }

  @Test
  void oneAddressError_doesNotStopTheOthers() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = allTermine();
    buchen(f.lehrauftrag(), "boese@example.com", slots.get(0));
    buchen(f.lehrauftrag(), "gut@example.com", slots.get(1));
    sender.reset();
    sender.failsFor.add("boese@example.com");

    recordAusfall.recordAusfall(List.of(slots.get(0).id().value(), slots.get(1).id().value()));

    assertThat(sender.attempted).hasSize(2);
    assertThat(sender.received).extracting(Message::empfaenger).containsExactly("gut@example.com");
  }
}
