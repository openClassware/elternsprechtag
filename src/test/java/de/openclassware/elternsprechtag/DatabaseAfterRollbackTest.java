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
 * A database on which a newer schema version has already run has to start again with an older
 * release, too.
 *
 * <p>That is the rollback case: the rolled-back image no longer brings along the migration applied
 * last, so Flyway finds an entry from the future in the history table. Flyway lets that pass by
 * default — its default value for {@code spring.flyway.ignore-migration-patterns} is exactly {@code
 * *:future}. But the property REPLACES this default value as soon as it is set, and set it is here:
 * for the demo seed (see {@link DatabaseAfterDemoOperationTest}). If {@code *:future} drops out of
 * the list in application.properties, every rolled-back instance refuses to start — and so does the
 * local development as soon as somebody switches back from a branch with a new migration.
 *
 * <p>Like {@link DatabaseAfterDemoOperationTest}, the test creates the state itself instead of
 * relying on a previous test class: first it migrates the test database with an additional
 * directory that brings along a later schema version, then it has the regular Flyway of this
 * context run over it — which does not know this directory.
 */
@SpringBootTest
@ActiveProfiles("test")
class DatabaseAfterRollbackTest {

  @Autowired private DataSource dataSource;

  /** The regular Flyway of this context: search paths and validation rules of the application. */
  @Autowired private Flyway flyway;

  @Test
  void stillStartsAfterRollbackToOlderSchemaVersion() {
    simulateLaterSchemaVersion();

    assertThatCode(() -> flyway.migrate()).doesNotThrowAnyException();
  }

  /** Leaves behind a database without the future migration — otherwise it outlives the test run. */
  @AfterEach
  void removeFutureMigration() {
    withoutFuture().clean();
    flyway.migrate();
  }

  private void simulateLaterSchemaVersion() {
    Flyway withFuture =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration", "classpath:db/zukunft")
            .cleanDisabled(false)
            .load();
    withFuture.clean();
    withFuture.migrate();
  }

  private Flyway withoutFuture() {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .cleanDisabled(false)
        .load();
  }
}
