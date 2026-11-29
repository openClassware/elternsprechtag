package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SprechtagStatusTest {

  /** The Abschluss is established by the daily job, not by the Organizer (#166). */
  @ParameterizedTest
  @EnumSource(SprechtagStatus.class)
  void abschliessenIsNeverSelectableByHand(SprechtagStatus status) {
    assertThat(status.selectableTransitions()).doesNotContain(SprechtagStatus.ABGESCHLOSSEN);
  }

  @Test
  void veroeffentlichterSprechtagOffersRevertingAndAbsagen() {
    assertThat(SprechtagStatus.VEROEFFENTLICHT.selectableTransitions())
        .containsExactlyInAnyOrder(SprechtagStatus.ENTWURF, SprechtagStatus.ABGESAGT);
  }

  /** The lifecycle itself still knows the Abschluss — otherwise the daily job could not do it. */
  @Test
  void theLifecycleStillKnowsTheAbschluss() {
    assertThat(SprechtagStatus.VEROEFFENTLICHT.allowedTransitions())
        .contains(SprechtagStatus.ABGESCHLOSSEN);
  }
}
