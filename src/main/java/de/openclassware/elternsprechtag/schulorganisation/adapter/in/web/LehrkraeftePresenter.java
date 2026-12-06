package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stateless presenter of the Lehrkräfte page and the Lehrkraft page: calls the use case ports,
 * turns domain refusals into messages. What is selected, searched or filtered is state of the
 * view, not kept here.
 */
@RequiredArgsConstructor
@Component
class LehrkraeftePresenter {

  private final ViewStammdaten viewStammdaten;
  private final MaintainStammdaten maintainStammdaten;

  List<LehrkraftItem> list(String search, boolean includeStillgelegt) {
    return viewStammdaten.lehrkraefte(search, includeStillgelegt);
  }

  Optional<LehrkraftItem> find(UUID id) {
    return viewStammdaten.lehrkraft(id);
  }

  /** @return the refusal, or a notice for the success */
  Message create(String firstName, String lastName, String kuerzel) {
    return attempt(
        displayName(firstName, lastName),
        kuerzel,
        () -> maintainStammdaten.createLehrkraft(firstName, lastName, kuerzel),
        "stammdaten.lehrkraefte.created");
  }

  Message change(UUID id, String firstName, String lastName, String kuerzel) {
    return attempt(
        displayName(firstName, lastName),
        kuerzel,
        () -> maintainStammdaten.updateLehrkraft(id, firstName, lastName, kuerzel),
        "stammdaten.lehrkraefte.changed");
  }

  Message stilllegen(List<UUID> ids) {
    return attempt(
        String.valueOf(ids.size()),
        null,
        () -> maintainStammdaten.lehrkraefteStilllegen(ids),
        ids.size() == 1
            ? "stammdaten.lehrkraefte.stillgelegt.one"
            : "stammdaten.lehrkraefte.stillgelegt.other");
  }

  Message reaktivieren(LehrkraftItem lehrkraft) {
    return attempt(
        displayName(lehrkraft.firstName(), lehrkraft.lastName()),
        lehrkraft.kuerzel(),
        () -> maintainStammdaten.lehrkraftReaktivieren(lehrkraft.id()),
        "stammdaten.lehrkraefte.reaktiviert");
  }

  static String displayName(LehrkraftItem lehrkraft) {
    return displayName(lehrkraft.firstName(), lehrkraft.lastName());
  }

  static String displayName(String firstName, String lastName) {
    return (firstName == null ? "" : firstName.strip())
        + " "
        + (lastName == null ? "" : lastName.strip());
  }

  /** A duplicate Kürzel is named by the Kürzel, everything else by what the Organizer typed. */
  private static Message attempt(
      String parameter, String kuerzel, Runnable action, String successKey) {
    try {
      action.run();
      return Message.notice(successKey, parameter);
    } catch (DuplicateStammdatumException e) {
      return StammdatenMessages.messageFor(
          e, e.merkmal() == Merkmal.LEHRKRAFT_KUERZEL ? kuerzel : parameter);
    } catch (RuntimeException e) {
      return StammdatenMessages.messageFor(e, parameter);
    }
  }
}
