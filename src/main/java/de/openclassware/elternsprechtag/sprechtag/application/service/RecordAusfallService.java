package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.AusfallRecorded;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bulk action "Lehrkraft fällt aus" (Issue #156): marks a list of Termine as entfallen, in the same
 * two stages as {@code SendErinnerungenService} — the read side only delivers the offer, checking
 * and changing happen at every single {@code Termin} aggregate, one transaction per Termin ({@link
 * AusfallMarkingService}), so that a single failure does not roll back the others.
 *
 * <p>This method stays {@code @Transactional}, not for the Termine — those run in their own —, but
 * so that {@link DomainEvents#publish} happens within an active transaction: only then does the
 * {@code @TransactionalEventListener(AFTER_COMMIT)} of the dispatch fire.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class RecordAusfallService implements RecordAusfall {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final TerminQueries terminQueries;
  private final BuchungQueries buchungQueries;
  private final AusfallMarkingService marking;
  private final DomainEvents domainEvents;

  @Override
  @Transactional(readOnly = true)
  public Offer offer(UUID sprechtagId, UUID lehrkraftId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    List<SlotRow> slots =
        terminQueries.ausfallSlots(id, LehrkraftId.of(lehrkraftId)).stream()
            .map(
                row ->
                    new SlotRow(
                        row.terminId(),
                        row.time(),
                        toSlotState(row.state()),
                        row.schuelerName(),
                        row.elternName(),
                        row.empfaengerKey()))
            .toList();
    // The same question as when marking as entfallen, only as a preview: it may become outdated
    // until the click.
    boolean nachbuchbar =
        sprechtage
            .load(id)
            .map(sprechtag -> sprechtag.acceptsElternBuchungen(LocalDateTime.now()))
            .orElse(false);
    return new Offer(slots, nachbuchbar);
  }

  private static SlotState toSlotState(TerminQueries.AusfallSlotState state) {
    return switch (state) {
      case BUCHBAR -> SlotState.BUCHBAR;
      case VERGEBEN -> SlotState.VERGEBEN;
      case ENTFALLEN -> SlotState.ENTFALLEN;
    };
  }

  @Override
  @Transactional
  public Result recordAusfall(List<UUID> rawTerminIds) {
    if (rawTerminIds == null || rawTerminIds.isEmpty()) {
      return new Result(0, 0);
    }
    List<TerminId> terminIds = rawTerminIds.stream().map(TerminId::of).toList();

    // The same precondition as with the Storno and checked for the same reason: the Auswertung
    // route is reachable by URL for every Sprechtag status. Determined through the first Termin —
    // the dialog exclusively offers Termine of the same Sprechtag.
    Termin first =
        termine
            .load(terminIds.get(0))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Termin not found: " + terminIds.get(0).value()));
    Sprechtag sprechtag =
        sprechtage
            .load(first.sprechtag())
            .orElseThrow(
                () ->
                    new IllegalStateException("Termin without a Sprechtag: " + first.id().value()));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      throw new SprechtagNotVeroeffentlichtException(
          "Ausfall only at a veröffentlichter Sprechtag, not at " + sprechtag.status());
    }
    // Decided when writing, not when sending: whether the mail carries the Zugangs-Link depends on
    // the state at the moment of the Ausfall (Issue #109). The rule itself is known to the
    // aggregate alone.
    boolean nachbuchbar = sprechtag.acceptsElternBuchungen(LocalDateTime.now());

    int entfalleneTermine = 0;
    List<BuchungId> stornierteBuchungen = new ArrayList<>();
    for (TerminId terminId : terminIds) {
      try {
        Optional<AusfallMarkingService.Result> result = marking.recordAusfall(terminId);
        if (result.isPresent()) {
          entfalleneTermine++;
          result.get().stornierteBuchung().ifPresent(stornierteBuchungen::add);
        }
      } catch (RuntimeException e) {
        log.warn(
            "Termin {} could not be marked as entfallen: {}", terminId.value(), e.getMessage());
      }
    }

    int notifiedAddresses = 0;
    if (!stornierteBuchungen.isEmpty()) {
      notifiedAddresses =
          (int)
              buchungQueries.receipts(stornierteBuchungen).stream()
                  .map(ReceiptRow::elternEmail)
                  .distinct()
                  .count();
      domainEvents.publish(new AusfallRecorded(stornierteBuchungen, nachbuchbar));
    }
    return new Result(entfalleneTermine, notifiedAddresses);
  }
}
