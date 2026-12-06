package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten.LehrauftraegeErteilt;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftLehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

  // --- Lehraufträge on the page of the Lehrkraft ------------------------------------------------

  /** Why a Lehrauftrag is not offered to Eltern although it is active; the first reason counts. */
  enum Verdeckt {
    NONE,
    LEHRKRAFT,
    FACH,
    KLASSE
  }

  /** One Klasse in the line of a Fach. */
  record KlasseEntry(UUID lehrauftragId, UUID klasseId, String name, Verdeckt verdeckt) {}

  /** The line of a Fach: its Klassen in the order of the list. */
  record FachRow(UUID fachId, String fach, List<KlasseEntry> klassen) {

    boolean hasKlassen() {
      return !klassen.isEmpty();
    }
  }

  /** The active Lehraufträge of the Lehrkraft, one {@link FachRow} per Fach. */
  List<FachRow> rows(LehrkraftItem lehrkraft) {
    Map<UUID, String> names = new LinkedHashMap<>();
    Map<UUID, List<KlasseEntry>> klassen = new LinkedHashMap<>();
    for (LehrkraftLehrauftrag item : viewStammdaten.lehrauftraegeOf(lehrkraft.id())) {
      Verdeckt verdeckt =
          lehrkraft.stillgelegt()
              ? Verdeckt.LEHRKRAFT
              : item.fachStillgelegt()
                  ? Verdeckt.FACH
                  : item.klasseStillgelegt() ? Verdeckt.KLASSE : Verdeckt.NONE;
      names.putIfAbsent(item.fachId(), item.fach());
      klassen
          .computeIfAbsent(item.fachId(), _ -> new ArrayList<>())
          .add(new KlasseEntry(item.id(), item.klasseId(), item.klasse(), verdeckt));
    }
    return names.entrySet().stream()
        .map(e -> new FachRow(e.getKey(), e.getValue(), List.copyOf(klassen.get(e.getKey()))))
        .toList();
  }

  /** The Klassen that may still be added to the line: active and not yet erteilt in this Fach. */
  List<KlasseItem> offeredKlassen(FachRow row) {
    Set<UUID> taken = new HashSet<>();
    row.klassen().forEach(klasse -> taken.add(klasse.klasseId()));
    return viewStammdaten.klassen("", false).stream()
        .filter(klasse -> !taken.contains(klasse.id()))
        .toList();
  }

  /** The active Fächer that have no line yet — neither a Lehrauftrag nor a line just opened. */
  List<FachItem> offeredFaecher(List<FachRow> rows, Collection<UUID> opened) {
    Set<UUID> taken = new HashSet<>(opened);
    rows.forEach(row -> taken.add(row.fachId()));
    return viewStammdaten.faecher("", false).stream()
        .filter(fach -> !taken.contains(fach.id()))
        .toList();
  }

  /** All Lehrkräfte, stillgelegte included — what "Vorige" and "Nächste Lehrkraft" page through. */
  List<LehrkraftItem> all() {
    return viewStammdaten.lehrkraefte("", true);
  }

  Message erteilen(UUID lehrkraftId, UUID fachId, List<UUID> klasseIds, String fachName) {
    try {
      LehrauftraegeErteilt result =
          maintainStammdaten.lehrauftraegeErteilen(lehrkraftId, fachId, klasseIds);
      String neu = String.valueOf(result.neu());
      return switch (result.vorhanden()) {
        case 0 -> Message.notice("stammdaten.lehrauftraege.erteilt", neu);
        case 1 -> Message.notice("stammdaten.lehrauftraege.erteilt.one-vorhanden", neu, "1");
        default ->
            Message.notice(
                "stammdaten.lehrauftraege.erteilt.other-vorhanden",
                neu,
                String.valueOf(result.vorhanden()));
      };
    } catch (RuntimeException e) {
      return StammdatenMessages.messageFor(e, fachName);
    }
  }

  Message stilllegenLehrauftraege(List<UUID> ids) {
    return attempt(
        String.valueOf(ids.size()),
        null,
        () -> maintainStammdaten.lehrauftraegeStilllegen(ids),
        ids.size() == 1
            ? "stammdaten.lehrauftraege.stillgelegt.one"
            : "stammdaten.lehrauftraege.stillgelegt.other");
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
