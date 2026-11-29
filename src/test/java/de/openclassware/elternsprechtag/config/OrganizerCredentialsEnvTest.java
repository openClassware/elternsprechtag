package de.openclassware.elternsprechtag.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

/**
 * In the container the access of the Organizer is set exclusively through environment variables —
 * locally, on the other hand, the defaults always apply. This test therefore starts the context
 * with a simulated environment and checks what actually happens in the demo: that the bcrypt hash
 * set is accepted on login.
 *
 * <p>Background: if the variables were named like the properties
 * (ELTERNSPRECHTAG_SECURITY_ORGANIZER_*), Spring's relaxed binding binds them directly to the
 * property and displaces the {bcrypt} prefix from application.properties — the login then fails
 * with "no default password encoder configured".
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = OrganizerCredentialsEnvTest.SimulatedEnvironment.class)
class OrganizerCredentialsEnvTest {

  private static final String PLAIN_TEXT = "GeheimesDemoPasswort";
  private static final String HASH = new BCryptPasswordEncoder().encode(PLAIN_TEXT);

  static class SimulatedEnvironment
      implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
      context
          .getEnvironment()
          .getPropertySources()
          .addFirst(
              new SystemEnvironmentPropertySource(
                  "simulatedEnvironment",
                  Map.of("ORGANIZER_USERNAME", "demo", "ORGANIZER_PASSWORD_HASH", HASH)));
    }
  }

  @Autowired private UserDetailsService userDetailsService;

  @Test
  void acceptsTheHashFromTheEnvironment() {
    PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    var organizer = userDetailsService.loadUserByUsername("demo");

    assertThat(encoder.matches(PLAIN_TEXT, organizer.getPassword())).isTrue();
  }
}
