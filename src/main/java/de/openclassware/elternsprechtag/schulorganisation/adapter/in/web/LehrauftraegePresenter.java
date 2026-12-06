package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten.LehrauftraegeReaktiviert;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrauftragItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrauftragSuche;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stateless presenter of the Lehraufträge page (Gesamtliste): calls the use case ports, turns
 * results and domain refusals into messages. What is selected, searched or filtered is state of the
 * view, not kept here.
 */
@RequiredArgsConstructor
@Component
class LehrauftraegePresenter {

  private final ViewStammdaten viewStammdaten;
  private final MaintainStammdaten maintainStammdaten;

  List<LehrauftragItem> list(
      String search, UUID klasseId, UUID fachId, boolean includeStillgelegt) {
    return viewStammdaten.lehrauftraege(
        new LehrauftragSuche(search, klasseId, fachId, includeStillgelegt));
  }

  /** All Klassen, also the stillgelegte — an old Lehrauftrag may still stand in one. */
  List<KlasseItem> klassenForFilter() {
    return viewStammdaten.klassen(null, true);
  }

  List<FachItem> faecherForFilter() {
    return viewStammdaten.faecher(null, true);
  }

  Message stilllegen(List<UUID> ids) {
    String count = String.valueOf(ids.size());
    try {
      maintainStammdaten.lehrauftraegeStilllegen(ids);
      return Message.notice(
          ids.size() == 1
              ? "stammdaten.lehrauftraege.stillgelegt.one"
              : "stammdaten.lehrauftraege.stillgelegt.other",
          count);
    } catch (RuntimeException e) {
      return StammdatenMessages.messageFor(e, count);
    }
  }

  List<Message> reaktivieren(List<UUID> ids) {
    try {
      return messagesFor(maintainStammdaten.lehrauftraegeReaktivieren(ids));
    } catch (RuntimeException e) {
      return List.of(StammdatenMessages.messageFor(e, String.valueOf(ids.size())));
    }
  }

  /** The success and the conflicts are two statements: one may hold without the other. */
  static List<Message> messagesFor(LehrauftraegeReaktiviert result) {
    List<Message> messages = new ArrayList<>();
    if (result.reaktiviert() > 0) {
      messages.add(
          Message.notice(
              result.reaktiviert() == 1
                  ? "stammdaten.lehrauftraege.reaktiviert.one"
                  : "stammdaten.lehrauftraege.reaktiviert.other",
              String.valueOf(result.reaktiviert())));
    }
    if (result.konflikte() > 0) {
      messages.add(
          Message.error(
              "stammdaten.lehrauftraege.reaktiviert.konflikte",
              String.valueOf(result.konflikte())));
    }
    return messages;
  }
}
