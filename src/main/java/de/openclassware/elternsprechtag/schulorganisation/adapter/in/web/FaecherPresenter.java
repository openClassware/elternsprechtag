package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stateless presenter of the Fächer page: calls the use case ports, turns domain refusals into
 * messages. What is selected, searched or filtered is state of the view, not kept here.
 */
@RequiredArgsConstructor
@Component
class FaecherPresenter {

  private final ViewStammdaten viewStammdaten;
  private final MaintainStammdaten maintainStammdaten;

  List<FachItem> list(String search, boolean includeStillgelegt) {
    return viewStammdaten.faecher(search, includeStillgelegt);
  }

  /** @return the refusal, or a notice for the success */
  Message create(String name, String kuerzel) {
    return attempt(
        name,
        kuerzel,
        () -> maintainStammdaten.createFach(name, kuerzel),
        "stammdaten.faecher.created");
  }

  Message change(UUID id, String name, String kuerzel) {
    return attempt(
        name,
        kuerzel,
        () -> maintainStammdaten.updateFach(id, name, kuerzel),
        "stammdaten.faecher.changed");
  }

  Message stilllegen(List<UUID> ids) {
    return attempt(
        String.valueOf(ids.size()),
        null,
        () -> maintainStammdaten.faecherStilllegen(ids),
        ids.size() == 1
            ? "stammdaten.faecher.stillgelegt.one"
            : "stammdaten.faecher.stillgelegt.other");
  }

  Message reaktivieren(FachItem fach) {
    return attempt(
        fach.name(),
        fach.kuerzel(),
        () -> maintainStammdaten.fachReaktivieren(fach.id()),
        "stammdaten.faecher.reaktiviert");
  }

  /** A duplicate Kürzel is named by the Kürzel, everything else by what the Organizer typed. */
  private static Message attempt(
      String parameter, String kuerzel, Runnable action, String successKey) {
    try {
      action.run();
      return Message.notice(successKey, parameter);
    } catch (DuplicateStammdatumException e) {
      return StammdatenMessages.messageFor(e, e.merkmal() == Merkmal.FACH_KUERZEL ? kuerzel : parameter);
    } catch (RuntimeException e) {
      return StammdatenMessages.messageFor(e, parameter);
    }
  }
}
