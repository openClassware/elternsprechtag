package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Die Ersatzwerte eines Anonymisierungslaufs (Issue #126) — Feldkennung, Seed, laufende Nummer. */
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

  /** Über 999 hinaus wächst die Nummer einfach weiter, statt umzubrechen. */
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

  /** Die Adresse ist Betriebseinstellung — leer eingestellt, soll der Lauf gar nicht erst beginnen. */
  @Test
  void withoutEmailThereIsNoRun() {
    assertThatThrownBy(() -> Pseudonymization.create(" "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
