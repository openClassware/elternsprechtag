package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SupplementTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Termine ergänzen: the creation itself is {@link CreateTermine}, which only ever adds what is
 * missing; this service adds the question "for whom?" the Organizer is asked before.
 */
@RequiredArgsConstructor
@Service
class SupplementTermineService implements SupplementTermine {

  private final Sprechtage sprechtage;
  private final Lehrauftraege lehrauftraege;
  private final TerminQueries terminQueries;
  private final CreateTermine createTermine;

  @Override
  @Transactional(readOnly = true)
  public List<LehrkraftRef> lehrkraefteWithoutTermine(UUID sprechtagId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    Sprechtag sprechtag =
        sprechtage
            .load(id)
            .orElseThrow(
                () -> new IllegalArgumentException("Sprechtag not found: " + sprechtagId));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT || sprechtag.slots().isEmpty()) {
      return List.of();
    }
    Set<LehrkraftId> withTermine = terminQueries.lehrkraefteWithTermine(id);
    List<UUID> klassen = sprechtag.klassen().stream().map(KlasseId::value).toList();
    return LehrkraftSelection.byLehrkraft(lehrauftraege, klassen).stream()
        .filter(lehrauftrag -> !withTermine.contains(lehrauftrag.lehrkraft()))
        .map(SupplementTermineService::ref)
        .toList();
  }

  @Override
  @Transactional
  public int supplementTermine(UUID sprechtagId) {
    return createTermine.createTermine(sprechtagId);
  }

  private static LehrkraftRef ref(LehrauftragData lehrauftrag) {
    return new LehrkraftRef(lehrauftrag.lehrkraft().value(), lehrauftrag.displayName());
  }
}
