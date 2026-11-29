package de.openclassware.elternsprechtag.sprechtag;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Common Spring test configuration of the use case seam.
 *
 * <p>Bundles in one place what so far stood on every service test class separately. The reason is
 * not saving typing: the configuration here decides against which database testing happens.
 * Scattered across five classes, one forgotten annotation is enough for a new service test to
 * silently run against a different database than all the others.
 *
 * <p>It lies in the root package of the context because both sides need it: the use case tests
 * under {@code application.service} and the dispatch tests under {@code adapter.out.mail}, which
 * demand the same setup including fixtures.
 *
 * <p>The {@code @Import} lists specific to the domain deliberately stay with the individual test
 * classes — they differ per test and belong where they are read.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@DataJdbcTest
// Test against the configured Postgres, not against a substituted database. Otherwise the slice
// replaces the data source by default (Replace.NON_TEST) with an embedded one — the suite would
// stay green, but would run against a different database than production. Only this way does the
// same migration chain run in tests, too. The price: the use case tests need a running database
// (see docs/ci.md).
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
// Flyway is not part of the @DataJdbcTest slice. Without this line the test database would stand
// there without a schema and every access would run against empty tables. With it, the same
// migration chain runs in tests as in operation — and because since Hibernate was dropped nobody
// checks any more at context start whether schema and persistence model match, this here is the
// place where a forgotten migration comes to light.
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
// A test database of its own instead of the development database. Mandatory, not cosmetic: the
// fixture cleanup in AbstractServiceTest clears all tables before every test — against
// `elternsprechtag` a test run would empty the data someone is currently developing with. See
// src/test/resources/application-test.properties.
@ActiveProfiles("test")
// No enclosing test transaction: the fixture saves commit immediately, so that the services' own
// transaction boundaries stay observable for real. Taken over from the previous test classes — see
// AbstractServiceTest.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public @interface ServiceTest {}
