package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * The replacement values of an Anonymisierung run (Issue #126) — field identifier, seed, running
 * number.
 */
class PseudonymizationTest {

  private static final String EMAIL = "anonym@schule.example";

  @Test
  void countsUpWithinTheRun() {
    Pseudonymization run = Pseudonymization.withSeed("ab12", EMAIL);

    assertThat(run.nextFamilie())
        .isEqualTo(new Familie("Eltern-ab12-001", "Schueler-ab12-001", EMAIL));
    assertThat(run.nextFamilie())
        .isEqualTo(new Familie("Eltern-ab12-002", "Schueler-ab12-002", EMAIL));
  }

  /** Beyond 999 the number simply goes on growing instead of wrapping around. */
  @Test
  void beyondThreeDigits_numberStaysUnique() {
    Pseudonymization run = Pseudonymization.withSeed("ab12", EMAIL);
    for (int i = 0; i < 999; i++) {
      run.nextFamilie();
    }

    assertThat(run.nextFamilie().elternName()).isEqualTo("Eltern-ab12-1000");
  }

  @Test
  void eachRunGetsItsOwnSeed() {
    assertThat(Pseudonymization.create(EMAIL).seed())
        .isNotEqualTo(Pseudonymization.create(EMAIL).seed());
  }

  @Test
  void withoutSeedThereIsNoRun() {
    assertThatThrownBy(() -> Pseudonymization.withSeed(" ", EMAIL))
        .isInstanceOf(IllegalArgumentException.class);
  }

  /**
   * The address is an operating setting — set to empty, the run should not start in the first
   * place.
   */
  @Test
  void withoutEmailThereIsNoRun() {
    assertThatThrownBy(() -> Pseudonymization.create(" "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
