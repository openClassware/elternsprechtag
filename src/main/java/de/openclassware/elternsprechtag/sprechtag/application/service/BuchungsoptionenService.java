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
class BuchungsoptionenService implements ViewBuchungOptions {

  private final SprechtagQueries sprechtagAnsichten;
  private final Lehrauftraege lehrauftraege;
  private final TerminQueries terminAnsichten;

  @Override
  @Transactional(readOnly = true)
  public List<LehrkraftOption> loadLehrkraftOptions(UUID sprechtagId, UUID klasseId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    SprechtagQueries.Header kopf =
        sprechtagAnsichten
            .header(id)
            .orElseThrow(
                () -> new IllegalArgumentException("Sprechtag nicht gefunden: " + sprechtagId));

    Map<UUID, List<SlotOption>> slotsJeLehrkraft = new LinkedHashMap<>();
    for (SlotRow slot : terminAnsichten.slots(id)) {
      slotsJeLehrkraft
          .computeIfAbsent(slot.lehrkraftId(), k -> new ArrayList<>())
          .add(new SlotOption(slot.terminId(), slot.time(), slot.buchbar()));
    }

    // Fächer je Lehrkraft über alle teilnehmenden Klassen des Sprechtags (Scope: dieser Sprechtag) —
    // nur informativ, deshalb bewusst weiter gefasst als die gewählte Klasse.
    Map<UUID, TreeSet<String>> faecherJeLehrkraft = new LinkedHashMap<>();
    for (UUID teilnehmende : kopf.klasseIds()) {
      for (LehrauftragData auftrag : lehrauftraege.forKlasse(teilnehmende)) {
        faecherJeLehrkraft
            .computeIfAbsent(auftrag.lehrkraft().value(), k -> new TreeSet<>())
            .add(auftrag.fach());
      }
    }

    // Zur Wahl stehen nur die Lehrkräfte der gewählten Klasse — dieselbe Regel wie in der
    // Auswertung, nur auf eine Klasse angewandt.
    List<LehrkraftOption> optionen = new ArrayList<>();
    for (LehrauftragData auftrag :
        Lehrkraftauswahl.jeLehrkraft(lehrauftraege, List.of(klasseId))) {
      UUID lehrerId = auftrag.lehrkraft().value();
      optionen.add(
          new LehrkraftOption(
              auftrag.id().value(),
              lehrerId,
              auftrag.kuerzel(),
              auftrag.displayName(),
              new ArrayList<>(faecherJeLehrkraft.getOrDefault(lehrerId, new TreeSet<>())),
              slotsJeLehrkraft.getOrDefault(lehrerId, List.of())));
    }
    return optionen;
  }
}
