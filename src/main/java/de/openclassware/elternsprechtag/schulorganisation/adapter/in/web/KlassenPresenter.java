package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stateless presenter of the Klassen page: calls the use case ports, turns domain refusals into
 * messages. What is selected, searched or filtered is state of the view, not kept here.
 */
@RequiredArgsConstructor
@Component
class KlassenPresenter {

  private final ViewStammdaten viewStammdaten;
  private final MaintainStammdaten maintainStammdaten;

  List<KlasseItem> list(String search, boolean includeStillgelegt) {
    return viewStammdaten.klassen(search, includeStillgelegt);
  }

  /** @return the refusal, or a notice for the success */
  Message create(String name) {
    return attempt(name, () -> maintainStammdaten.createKlasse(name), "stammdaten.klassen.created");
  }

  Message rename(UUID id, String name) {
    return attempt(
        name, () -> maintainStammdaten.updateKlasse(id, name), "stammdaten.klassen.renamed");
  }

  Message stilllegen(List<UUID> ids) {
    return attempt(
        String.valueOf(ids.size()),
        () -> maintainStammdaten.klassenStilllegen(ids),
        ids.size() == 1
            ? "stammdaten.klassen.stillgelegt.one"
            : "stammdaten.klassen.stillgelegt.other");
  }

  Message reaktivieren(UUID id, String name) {
    return attempt(
        name, () -> maintainStammdaten.klasseReaktivieren(id), "stammdaten.klassen.reaktiviert");
  }

  private static Message attempt(String parameter, Runnable action, String successKey) {
    try {
      action.run();
      return Message.notice(successKey, parameter);
    } catch (RuntimeException e) {
      return StammdatenMessages.messageFor(e, parameter);
    }
  }
}
