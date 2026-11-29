package de.openclassware.elternsprechtag;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Brings the complete Schulorganisation context into a slice test: the two use case services and
 * the outbound adapters.
 *
 * <p>As with {@link SprechtagContextTestConfig}, deliberately a {@code @ComponentScan} instead of a
 * list of classes — services and adapters are package-private, to the outside the port holds.
 */
@Configuration
@ComponentScan("de.openclassware.elternsprechtag.schulorganisation")
public class SchulorganisationContextTestConfig {}
