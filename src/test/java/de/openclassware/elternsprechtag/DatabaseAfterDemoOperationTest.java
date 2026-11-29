package de.openclassware.elternsprechtag;

import static org.assertj.core.api.Assertions.assertThatCode;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * A database that once ran under the profile {@code demo} has to start again without this profile,
 * too.
 *
 * <p>The demo seed is a repeatable migration in a directory that only the {@code demo} profile has
 * in its search paths. Without the profile Flyway therefore finds an applied entry in the history
 * table for which there is no script any more — and simply refuses to work ("Detected applied
 * migration not resolved locally"). That would have hit above all the local development, where the
 * same database starts sometimes with and sometimes without {@code demo}. It is caught by {@code
 * spring.flyway.ignore-migration-patterns} in application.properties.
 *
 * <p>The test creates the state itself instead of relying on a previous test class: first it
 * migrates the test database like a demo instance, then it has the regular Flyway of this context
 * run over it — which does not know {@code db/demo}.
 */
@SpringBootTest
@ActiveProfiles("test")
class DatabaseAfterDemoOperationTest {

  @Autowired private DataSource dataSource;

  /** The regular Flyway of this context: search paths and validation rules of the application. */
  @Autowired private Flyway flyway;

  @Test
  void stillStartsWithoutDemoProfile() {
    simulateDemoInstance();

    assertThatCode(() -> flyway.migrate()).doesNotThrowAnyException();
  }

  /** Leaves behind a database without demo traces — the history table outlives the test run. */
  @AfterEach
  void removeDemoTraces() {
    withoutDemo().clean();
    flyway.migrate();
  }

  private void simulateDemoInstance() {
    Flyway withDemo =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration", "classpath:db/demo")
            .cleanDisabled(false)
            .load();
    withDemo.clean();
    withDemo.migrate();
  }

  private Flyway withoutDemo() {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .cleanDisabled(false)
        .load();
  }
}
