package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * How Lehraufträge become a list of Lehrkräfte — the one place for a rule that two use cases need
 * alike: the Auswertung for the Termin plan, the Buchung options for the selection.
 *
 * <p>The rule: one entry per Lehrkraft, namely the Lehrauftrag with the alphabetically first Fach
 * (the port returns sorted by name of the Fach, the first {@code putIfAbsent} wins); then sorted by
 * last name. Which Lehrauftrag provides the entry is irrelevant for Kürzel and name — for the
 * {@code lehrauftragId} as Buchungsziel, however, it is not, and that is why the selection is fixed
 * instead of arbitrary.
 */
final class LehrkraftSelection {

  private LehrkraftSelection() {}

  /**
   * The Lehrkräfte of these Klassen, deduplicated and sorted by last name. Several Klassen yield
   * one list — a Lehrkraft who teaches two participating Klassen appears once.
   */
  static List<LehrauftragData> byLehrkraft(Lehrauftraege lehrauftraege, List<UUID> klasseIds) {
    Map<UUID, LehrauftragData> lehrauftragByLehrkraft = new LinkedHashMap<>();
    for (UUID klasseId : klasseIds) {
      for (LehrauftragData lehrauftrag : lehrauftraege.forKlasse(klasseId)) {
        lehrauftragByLehrkraft.putIfAbsent(lehrauftrag.lehrkraft().value(), lehrauftrag);
      }
    }
    List<LehrauftragData> selected = new ArrayList<>(lehrauftragByLehrkraft.values());
    selected.sort(Comparator.comparing(LehrauftragData::lastName, String.CASE_INSENSITIVE_ORDER));
    return selected;
  }
}
