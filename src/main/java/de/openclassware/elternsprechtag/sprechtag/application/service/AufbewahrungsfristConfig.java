package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.domain.Aufbewahrungsfrist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one {@link Aufbewahrungsfrist} of the operation ({@code
 * elternsprechtag.aufbewahrungsfrist-tage}).
 *
 * <p>Two use cases calculate with it: the Anonymisierung run (#126) and the early warning of the
 * Sprechtag list (#128). If both read the property themselves, they could drift apart, and the list
 * would name a different date than the one on which the run actually removes the data.
 */
@Configuration
class AufbewahrungsfristConfig {

  @Bean
  Aufbewahrungsfrist aufbewahrungsfrist(
      @Value("${elternsprechtag.aufbewahrungsfrist-tage}") int days) {
    return Aufbewahrungsfrist.ofDays(days);
  }
}
