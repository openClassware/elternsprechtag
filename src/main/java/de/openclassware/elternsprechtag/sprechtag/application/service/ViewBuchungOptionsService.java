package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the selection of Lehrkräfte of the Eltern view: per Lehrkraft of the selected Klasse its
 * Slots, the Lehrauftrag resolved for (Klasse, Lehrkraft) and the Fächer of the Lehrkraft at this
 * Sprechtag.
 *
 * <p>Like the Auswertung, this use case puts two ports together in Java — Stammdaten from the
 * Schulorganisation, Slots from the query port of this context.
 */
@RequiredArgsConstructor
@Service
class ViewBuchungOptionsService implements ViewBuchungOptions {

  private final SprechtagQueries sprechtagQueries;
  private final Lehrauftraege lehrauftraege;
  private final TerminQueries terminQueries;

  @Override
  @Transactional(readOnly = true)
  public List<LehrkraftOption> loadLehrkraftOptions(UUID sprechtagId, UUID klasseId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    SprechtagQueries.Header header =
        sprechtagQueries
            .header(id)
            .orElseThrow(
                () -> new IllegalArgumentException("Sprechtag not found: " + sprechtagId));

    Map<UUID, List<SlotOption>> slotsByLehrkraft = new LinkedHashMap<>();
    for (SlotRow slot : terminQueries.slots(id)) {
      slotsByLehrkraft
          .computeIfAbsent(slot.lehrkraftId(), k -> new ArrayList<>())
          .add(new SlotOption(slot.terminId(), slot.time(), slot.buchbar()));
    }

    // Fächer per Lehrkraft across all participating Klassen of the Sprechtag (scope: this
    // Sprechtag) — purely informative, therefore deliberately wider than the selected Klasse.
    Map<UUID, TreeSet<String>> faecherByLehrkraft = new LinkedHashMap<>();
    for (UUID participating : header.klasseIds()) {
      for (LehrauftragData lehrauftrag : lehrauftraege.forKlasse(participating)) {
        faecherByLehrkraft
            .computeIfAbsent(lehrauftrag.lehrkraft().value(), k -> new TreeSet<>())
            .add(lehrauftrag.fach());
      }
    }

    // Only the Lehrkräfte of the selected Klasse are on offer — the same rule as in the Auswertung,
    // merely applied to one Klasse.
    List<LehrkraftOption> options = new ArrayList<>();
    for (LehrauftragData lehrauftrag :
        LehrkraftSelection.byLehrkraft(lehrauftraege, List.of(klasseId))) {
      UUID lehrkraftId = lehrauftrag.lehrkraft().value();
      // A Lehrkraft without Termine (joined after the Veröffentlichen) is offered to nobody until
      // the Organizer ergänzt the Termine.
      if (!slotsByLehrkraft.containsKey(lehrkraftId)) {
        continue;
      }
      options.add(
          new LehrkraftOption(
              lehrauftrag.id().value(),
              lehrkraftId,
              lehrauftrag.kuerzel(),
              lehrauftrag.displayName(),
              new ArrayList<>(faecherByLehrkraft.getOrDefault(lehrkraftId, new TreeSet<>())),
              slotsByLehrkraft.getOrDefault(lehrkraftId, List.of())));
    }
    return options;
  }
}
