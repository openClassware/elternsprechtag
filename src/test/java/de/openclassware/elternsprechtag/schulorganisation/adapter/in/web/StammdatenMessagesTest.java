package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException;
import org.junit.jupiter.api.Test;

/** The mapping of domain refusals to what the Organizer reads — plain JUnit, no Vaadin session. */
class StammdatenMessagesTest {

  @Test
  void aDuplicateNamesWhatCollides() {
    Message message =
        StammdatenMessages.messageFor(
            new DuplicateStammdatumException(Merkmal.KLASSE_NAME, "x", null), "5a");

    assertThat(message.error()).isTrue();
    assertThat(message.key()).isEqualTo("stammdaten.error.duplicate.klasse-name");
    assertThat(message.parameter()).isEqualTo("5a");
  }

  @Test
  void stillgelegtAndMissingHaveTheirOwnReason() {
    assertThat(
            StammdatenMessages.messageFor(new StammdatumStillgelegtException("x"), "5a").key())
        .isEqualTo("stammdaten.error.stillgelegt");
    assertThat(StammdatenMessages.messageFor(new StammdatumNotFoundException("x"), "5a").key())
        .isEqualTo("stammdaten.error.not-found");
  }

  @Test
  void anUnexpectedErrorIsNotSwallowed() {
    IllegalStateException unexpected = new IllegalStateException("boom");

    assertThatThrownBy(() -> StammdatenMessages.messageFor(unexpected, "5a")).isSameAs(unexpected);
  }
}
