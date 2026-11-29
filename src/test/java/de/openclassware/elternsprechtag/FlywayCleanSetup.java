package de.openclassware.elternsprechtag;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Has Flyway first drop the schema and then migrate anew on the start of the context — the course
 * of a demo whose database is emptied before the start, in one test run.
 *
 * <p>Without that the migration tests would depend on the order of the suite: the test database
 * outlives the test run, Flyway does not apply a migration already recorded again, and the service
 * tests clear all tables in between. The seed would then be there or not depending on the history
 * of runs. Only an actual cold start answers the question what a freshly set up instance finds.
 *
 * <p>Requires {@code spring.flyway.clean-disabled=false}; the test classes bring it along.
 */
@TestConfiguration
class FlywayCleanSetup {

  @Bean
  FlywayMigrationStrategy dropSchemaAndMigrate() {
    return flyway -> {
      flyway.clean();
      flyway.migrate();
    };
  }
}
