package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TimeRange;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the Termine of a veröffentlichter Sprechtag: one set of Slots per participating
 * Lehrkraft.
 *
 * <p>The use case puts two ports together in Java — the Slots are calculated by the Sprechtag, the
 * participating Lehrkräfte come from the Schulorganisation through the Lehraufträge of the selected
 * Klassen. No SQL joins across this boundary (ADR 0003).
 *
 * <p>Every Lehrkraft gets exactly <em>one</em> set of Slots, shared across all its Fächer and
 * Klassen at this Sprechtag: at 14:00 it can only hold one conversation, no matter in which Fach.
 *
 * <p>The call is additive, hence idempotent: only Lehrkräfte without any Termin get their Slots. Termine are created exclusively for a
 * veröffentlichter Sprechtag — an Entwurf does not have any Termine yet, and an abgesagter does not
 * get any more.
 */
@RequiredArgsConstructor
@Service
class CreateTermineService implements CreateTermine {

  private final Sprechtage sprechtage;
  private final Lehrauftraege lehrauftraege;
  private final Termine termine;
  private final TerminQueries terminQueries;

  @Override
  @Transactional
  public int createTermine(UUID sprechtagId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    Sprechtag sprechtag =
        sprechtage
            .load(id)
            .orElseThrow(
                () -> new IllegalArgumentException("Sprechtag not found: " + sprechtagId));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      return 0;
    }

    Set<LehrkraftId> lehrkraefte = participatingLehrkraefte(sprechtag);
    // Additive: whoever already has Termine is left alone. That makes the call idempotent and lets
    // the Organizer ergänzen later on.
    lehrkraefte.removeAll(terminQueries.lehrkraefteWithTermine(id));
    List<TimeRange> slots = sprechtag.slots();
    if (lehrkraefte.isEmpty() || slots.isEmpty()) {
      // No error, but no Sprechtag either at which anything could be gebucht. The caller reports it
      // to the Organizer (`ABDECKUNG.md` line 94).
      return 0;
    }

    List<Termin> created = new ArrayList<>(lehrkraefte.size() * slots.size());
    for (LehrkraftId lehrkraft : lehrkraefte) {
      for (TimeRange slot : slots) {
        created.add(Termin.create(id, lehrkraft, slot));
      }
    }
    termine.saveAll(created);
    return created.size();
  }

  /** The Lehrkräfte with a Lehrauftrag in a participating Klasse, each exactly once. */
  private Set<LehrkraftId> participatingLehrkraefte(Sprechtag sprechtag) {
    Set<LehrkraftId> lehrkraefte = new LinkedHashSet<>();
    for (KlasseId klasse : sprechtag.klassen()) {
      for (LehrauftragData lehrauftrag : lehrauftraege.forKlasse(klasse.value())) {
        lehrkraefte.add(lehrauftrag.lehrkraft());
      }
    }
    return lehrkraefte;
  }
}
