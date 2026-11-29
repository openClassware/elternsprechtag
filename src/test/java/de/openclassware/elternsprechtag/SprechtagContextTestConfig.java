package de.openclassware.elternsprechtag;

import de.openclassware.elternsprechtag.sprechtag.FakeBenachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

/**
 * Brings the complete Sprechtag context into a slice test: use case services, all outbound adapters
 * except the mail dispatch, and the event ingress — and in place of the mail dispatch the fake
 * {@link FakeBenachrichtigungen}.
 *
 * <p>The dispatch tests under {@code adapter.out.mail} want the real mail adapter with a fake
 * sender below it; they therefore put themselves together from the building blocks {@link Core} and
 * {@link EventIngress}. Otherwise there would be two {@code Benachrichtigungen} in one context.
 *
 * <p>{@code @TestConfiguration} instead of {@code @Configuration}, so that the tests with the full
 * application context do not pick it up on scanning — there the real mail adapter fulfills the
 * port.
 */
@TestConfiguration
@Import({SprechtagContextTestConfig.Core.class, SprechtagContextTestConfig.EventIngress.class})
public class SprechtagContextTestConfig {

  @Bean
  FakeBenachrichtigungen fakeBenachrichtigungen(BuchungQueries buchungQueries) {
    return new FakeBenachrichtigungen(buchungQueries);
  }

  /**
   * The context without anything fulfilling the {@code Benachrichtigungen} port and without the
   * event ingress.
   *
   * <p>Deliberately a {@code @ComponentScan} instead of a list of individual classes — the services
   * and adapters are package-private (to the outside the port holds), and a list of classes could
   * not even be written from here. The scan keeps the visibility boundary and the testability at
   * once.
   *
   * <p>Three adapters stay excluded, each for a reason of its own. The <b>web adapter</b> ({@code
   * adapter.in.web}) drives the context instead of serving it — its presenters belong in no slice
   * test that checks a rule. The <b>mail adapter</b> ({@code adapter.out.mail}) would bring along a
   * real sender; the dispatch tests want their fake there and therefore import exactly the classes
   * they check. The <b>event ingress</b> ({@code adapter.in.event}) would trigger the dispatch
   * after every operation — whoever checks a mail service by itself does not want that; whoever
   * wants it adds {@link EventIngress}. Every further adapter comes along automatically.
   *
   * <p>The Schulorganisation comes along because two outbound adapters of this context call its
   * {@code port/in} — without it the slice would lack its counterpart. The direction is one-sided
   * and stays so: the Schulorganisation context can be started alone, this one cannot.
   */
  @Configuration
  @ComponentScan(
      value = "de.openclassware.elternsprechtag.sprechtag",
      excludeFilters =
          @ComponentScan.Filter(
              type = FilterType.REGEX,
              pattern =
                  "de\\.openclassware\\.elternsprechtag\\.sprechtag\\.adapter"
                      + "\\.(in\\.web|in\\.event|out\\.mail)\\..*"))
  @Import(SchulorganisationContextTestConfig.class)
  public static class Core {}

  /**
   * The event ingress: after the commit of an operation it calls the {@code SendBenachrichtigungen}
   * use case. Without {@code @EnableAsync} it runs in the thread of the test — the dispatch can
   * thereby be observed deterministically.
   */
  @Configuration
  @ComponentScan("de.openclassware.elternsprechtag.sprechtag.adapter.in.event")
  public static class EventIngress {}
}
