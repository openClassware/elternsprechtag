package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.DefaultI18NProvider;
import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Provides the service tests with the building blocks from which {@link
 * AbsageBenachrichtigungService} words subject and text: the real {@link DefaultI18NProvider} on
 * {@code vaadin-i18n/translations.properties} and the {@link ElternsprechtagProperties} from {@code
 * application.properties}. Deliberately {@link BenachrichtigungConfig} is not imported — it would
 * additionally bring along a real sender bean where the tests want the fake.
 */
@TestConfiguration
@EnableConfigurationProperties(ElternsprechtagProperties.class)
class BenachrichtigungTextConfig {

  @Bean
  I18NProvider i18NProvider() {
    return new DefaultI18NProvider(List.of(Locale.GERMANY));
  }
}
