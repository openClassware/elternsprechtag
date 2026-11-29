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
 * Sammelaktion „Lehrkraft fällt aus" (Issue #156): lässt eine Liste von Terminen entfallen, mit
 * derselben Zweistufigkeit wie {@code ErinnernService} — Lesewege liefern nur das Angebot, geprüft
 * und geändert wird an jedem einzelnen {@code Termin}-Aggregat, eine Transaktion je Termin
 * ({@link AusfallMarkierungService}), damit ein einzelner Fehlschlag nicht die übrigen zurückrollt.
 *
 * <p>Diese Methode bleibt {@code @Transactional}, nicht für die Termine — die laufen in ihrer
 * eigenen —, sondern damit {@link DomainEvents#publish} innerhalb einer aktiven Transaktion
 * geschieht: Nur dann feuert der {@code @TransactionalEventListener(AFTER_COMMIT)} des Versands.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class EntfallenLassenService implements RecordAusfall {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final TerminQueries terminAnsichten;
  private final BuchungQueries buchungsAnsichten;
  private final AusfallMarkierungService markierung;
  private final DomainEvents ereignisse;

  @Override
  @Transactional(readOnly = true)
  public Offer offer(UUID sprechtagId, UUID lehrkraftId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    List<SlotRow> slots =
        terminAnsichten.ausfallSlots(id, LehrkraftId.of(lehrkraftId)).stream()
            .map(
                zeile ->
                    new SlotRow(
                        zeile.terminId(),
                        zeile.time(),
                        zuSlotZustand(zeile.state()),
                        zeile.schuelerName(),
                        zeile.elternName(),
                        zeile.empfaengerKey()))
            .toList();
    // Dieselbe Frage wie beim Entfallenlassen, nur als Vorschau: Sie darf bis zum Klick veralten.
    boolean nachbuchbar =
        sprechtage
            .load(id)
            .map(sprechtag -> sprechtag.acceptsElternBuchungen(LocalDateTime.now()))
            .orElse(false);
    return new Offer(slots, nachbuchbar);
  }

  private static SlotState zuSlotZustand(TerminQueries.AusfallSlotState zustand) {
    return switch (zustand) {
      case BUCHBAR -> SlotState.BUCHBAR;
      case VERGEBEN -> SlotState.VERGEBEN;
      case ENTFALLEN -> SlotState.ENTFALLEN;
    };
  }

  @Override
  @Transactional
  public Result recordAusfall(List<UUID> terminIdsRoh) {
    if (terminIdsRoh == null || terminIdsRoh.isEmpty()) {
      return new Result(0, 0);
    }
    List<TerminId> terminIds = terminIdsRoh.stream().map(TerminId::of).toList();

    // Dieselbe Vorbedingung wie beim Storno und aus demselben Grund geprüft: Die Auswertungs-Route
    // ist per URL für jeden Sprechtag-Status erreichbar. Ermittelt über den ersten Termin — der
    // Dialog bietet ausschließlich Termine desselben Sprechtags an.
    Termin erster =
        termine
            .load(terminIds.get(0))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Termin nicht gefunden: " + terminIds.get(0).value()));
    Sprechtag sprechtag =
        sprechtage
            .load(erster.sprechtag())
            .orElseThrow(
                () -> new IllegalStateException("Termin ohne Sprechtag: " + erster.id().value()));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      throw new SprechtagNotVeroeffentlichtException(
          "Ausfall nur an einem veröffentlichten Sprechtag, nicht bei " + sprechtag.status());
    }
    // Entschieden beim Schreiben, nicht beim Versand: Ob die Mail den Elternlink trägt, hängt am
    // Stand im Moment des Ausfalls (Issue #109). Die Regel selbst kennt allein das Aggregat.
    boolean nachbuchbar = sprechtag.acceptsElternBuchungen(LocalDateTime.now());

    int entfalleneTermine = 0;
    List<BuchungId> stornierteBuchungen = new ArrayList<>();
    for (TerminId terminId : terminIds) {
      try {
        Optional<AusfallMarkierungService.Ergebnis> ergebnis = markierung.entfallenLassen(terminId);
        if (ergebnis.isPresent()) {
          entfalleneTermine++;
          ergebnis.get().stornierteBuchung().ifPresent(stornierteBuchungen::add);
        }
      } catch (RuntimeException e) {
        log.warn(
            "Termin {} konnte nicht entfallen lassen werden: {}", terminId.value(), e.getMessage());
      }
    }

    int benachrichtigteAdressen = 0;
    if (!stornierteBuchungen.isEmpty()) {
      benachrichtigteAdressen =
          (int)
              buchungsAnsichten.receipts(stornierteBuchungen).stream()
                  .map(ReceiptRow::elternEmail)
                  .distinct()
                  .count();
      ereignisse.publish(new AusfallRecorded(stornierteBuchungen, nachbuchbar));
    }
    return new Result(entfalleneTermine, benachrichtigteAdressen);
  }
}
