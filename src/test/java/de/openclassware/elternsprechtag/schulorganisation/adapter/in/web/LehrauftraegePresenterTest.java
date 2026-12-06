package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten.LehrauftraegeReaktiviert;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What the Organizer reads after Reaktivieren — plain JUnit, no Vaadin session. */
class LehrauftraegePresenterTest {

  @Test
  void aCleanReaktivierenReportsOnlyTheCount() {
    assertThat(LehrauftraegePresenter.messagesFor(new LehrauftraegeReaktiviert(1, 0, 0)))
        .containsExactly(Message.notice("stammdaten.lehrauftraege.reaktiviert.one", "1"));
    assertThat(LehrauftraegePresenter.messagesFor(new LehrauftraegeReaktiviert(3, 0, 0)))
        .containsExactly(Message.notice("stammdaten.lehrauftraege.reaktiviert.other", "3"));
  }

  @Test
  void conflictsAreReportedAsTheirOwnErrorWithBothCausesCounted() {
    List<Message> messages =
        LehrauftraegePresenter.messagesFor(new LehrauftraegeReaktiviert(2, 1, 1));

    assertThat(messages)
        .containsExactly(
            Message.notice("stammdaten.lehrauftraege.reaktiviert.other", "2"),
            Message.error("stammdaten.lehrauftraege.reaktiviert.konflikte", "2"));
  }

  @Test
  void onlyConflictsReportOnlyTheConflicts() {
    assertThat(LehrauftraegePresenter.messagesFor(new LehrauftraegeReaktiviert(0, 0, 1)))
        .containsExactly(Message.error("stammdaten.lehrauftraege.reaktiviert.konflikte", "1"));
  }

  @Test
  void nothingToDoReportsNothing() {
    assertThat(LehrauftraegePresenter.messagesFor(new LehrauftraegeReaktiviert(0, 0, 0)))
        .isEmpty();
  }
}
