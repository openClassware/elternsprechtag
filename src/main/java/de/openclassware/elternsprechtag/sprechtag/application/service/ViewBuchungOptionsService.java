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
 * Baut die Lehrkraft-Auswahl der Eltern-Ansicht: je Lehrkraft der gewählten Klasse ihre Slots, der
 * für (Klasse, Lehrkraft) aufgelöste Lehrauftrag und die Fächer der Lehrkraft an diesem Sprechtag.
 *
 * <p>Wie die Auswertung fügt dieser Use Case zwei Ports in Java zusammen — Stammdaten aus der
 * Schulorganisation, Slots aus dem Query-Port dieses Kontexts.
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
                () -> new IllegalArgumentException("Sprechtag nicht gefunden: " + sprechtagId));

    Map<UUID, List<SlotOption>> slotsByLehrkraft = new LinkedHashMap<>();
    for (SlotRow slot : terminQueries.slots(id)) {
      slotsByLehrkraft
          .computeIfAbsent(slot.lehrkraftId(), k -> new ArrayList<>())
          .add(new SlotOption(slot.terminId(), slot.time(), slot.buchbar()));
    }

    // Fächer je Lehrkraft über alle teilnehmenden Klassen des Sprechtags (Scope: dieser Sprechtag) —
    // nur informativ, deshalb bewusst weiter gefasst als die gewählte Klasse.
    Map<UUID, TreeSet<String>> faecherByLehrkraft = new LinkedHashMap<>();
    for (UUID participating : header.klasseIds()) {
      for (LehrauftragData lehrauftrag : lehrauftraege.forKlasse(participating)) {
        faecherByLehrkraft
            .computeIfAbsent(lehrauftrag.lehrkraft().value(), k -> new TreeSet<>())
            .add(lehrauftrag.fach());
      }
    }

    // Zur Wahl stehen nur die Lehrkräfte der gewählten Klasse — dieselbe Regel wie in der
    // Auswertung, nur auf eine Klasse angewandt.
    List<LehrkraftOption> options = new ArrayList<>();
    for (LehrauftragData lehrauftrag :
        LehrkraftSelection.byLehrkraft(lehrauftraege, List.of(klasseId))) {
      UUID lehrkraftId = lehrauftrag.lehrkraft().value();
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
