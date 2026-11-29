package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verschiebt eine Buchung auf einen anderen freien Slot derselben Lehrkraft — Storno und Neubuchung
 * in einem Zug (ADR 0005). Kein Fall für {@link BuchungsvorgangService}: Der dort geteilte
 * Mechanismus bucht nur, hier kommt eine Stornierung am eigenen Aggregat hinzu, und das Buchungsziel
 * wird nicht neu aufgelöst, sondern aus der alten Buchung übernommen.
 *
 * <p><b>Reihenfolge entscheidet.</b> Zuerst wird der neue Slot gebucht und sofort gespeichert —
 * erst wenn er sicher steht, wird der alte storniert. Scheitert die Neubuchung, bleibt die alte
 * Buchung unangetastet; scheitert das Speichern der Stornierung, rollt die ganze Transaktion
 * zurück und nimmt die eben gespeicherte Neubuchung mit zurück. So steht die Familie nie ohne
 * Termin da.
 */
@RequiredArgsConstructor
@Service
class UmbuchenService implements Umbuchen {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final TerminQueries terminQueries;
  private final DomainEvents domainEvents;
  private final PseudonymProvider pseudonymProvider;

  @Override
  @Transactional(readOnly = true)
  public List<SlotOption> buchbareSlots(UUID buchungId) {
    Termin oldTermin =
        termine
            .loadByBuchung(BuchungId.of(buchungId))
            .orElseThrow(
                () -> new BuchungNotFoundException("Buchung nicht gefunden: " + buchungId));
    UUID lehrkraft = oldTermin.lehrkraft().value();
    // Die vorhandene Slot-Abfrage der Eltern-Ansicht, hier in Java auf eine Lehrkraft eingeengt —
    // kein neues SQL, kein neuer Query-Port.
    return terminQueries.slots(oldTermin.sprechtag()).stream()
        .filter(SlotRow::buchbar)
        .filter(slot -> slot.lehrkraftId().equals(lehrkraft))
        .map(slot -> new SlotOption(slot.terminId(), slot.time()))
        .toList();
  }

  @Override
  @Transactional
  public UUID umbuchen(UmbuchenRequest request) {
    BuchungId oldId = BuchungId.of(request.buchungId());
    Termin oldTermin =
        termine
            .loadByBuchung(oldId)
            .orElseThrow(
                () ->
                    new BuchungNotFoundException("Buchung nicht gefunden: " + request.buchungId()));

    // Dieselbe Vorbedingung wie beim Storno und aus demselben Grund hier geprüft: Die
    // Auswertungs-Route ist per URL für jeden Sprechtag-Status erreichbar.
    Sprechtag sprechtag =
        sprechtage
            .load(oldTermin.sprechtag())
            .orElseThrow(
                () ->
                    new IllegalStateException("Termin ohne Sprechtag: " + oldTermin.id().value()));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      throw new SprechtagNotVeroeffentlichtException(
          "Umbuchen nur an einem veröffentlichten Sprechtag, nicht bei " + sprechtag.status());
    }

    // Dieselbe Prüfung wie beim Storno: Nur die aktuell aktive Buchung ihres Termins darf umgebucht
    // werden — ein zweiter Klick aus einem alten Browser-Tab soll nicht stillschweigend eine
    // inzwischen andere Buchung verschieben.
    Optional<Buchung> active = oldTermin.activeBuchung();
    if (active.isEmpty() || !active.get().id().equals(oldId)) {
      throw new BuchungAlreadyStorniertException(
          "Buchung ist nicht die aktive Buchung ihres Termins: " + request.buchungId());
    }
    Buchung oldBuchung = active.get();

    Termin newTermin =
        termine
            .load(TerminId.of(request.newTerminId()))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Termin nicht gefunden: " + request.newTerminId()));

    LocalDateTime now = LocalDateTime.now();
    BuchungId newId;
    try {
      // Das Buchungsziel kommt unverändert aus der alten Buchung — nicht neu aus der
      // Schulorganisation geholt. Ein inzwischen stillgelegter Lehrauftrag blockiert das Umbuchen
      // deshalb nicht.
      newId =
          newTermin.buchen(
              oldBuchung.familie(), oldBuchung.buchungsziel(),
              oldBuchung.notiz().orElse(null),
              now);
      // Sofort speichern, damit ein Versionskonflikt hier auftritt und die alte Buchung unberührt
      // bleibt — nach demselben Muster wie in BuchungsvorgangService.
      termine.save(newTermin);
    } catch (OptimisticLockingFailureException conflict) {
      throw new TerminVergebenException("Der gewählte Termin wurde soeben vergeben.");
    }

    oldTermin.stornieren(oldId);
    // Die Angaben leben in der neuen Buchung weiter; die alte bliebe nur eine Dublette mit Namen,
    // die der Schalter „Stornierte anzeigen" wieder hervorholte (Issue #129).
    oldTermin.angabenEntfernen(oldId, pseudonymProvider.newRun(), now, true);
    try {
      termine.save(oldTermin);
    } catch (OptimisticLockingFailureException conflict) {
      // Zwischen dem Laden und dem Stornieren kam jemand anders an dieselbe Buchung — fachlich
      // derselbe Fall wie beim Storno. Die Transaktion rollt vollständig zurück, die eben
      // gespeicherte Neubuchung eingeschlossen.
      throw new BuchungAlreadyStorniertException(
          "Buchung wurde soeben von anderer Stelle verändert: " + request.buchungId());
    }
    // Das Storno-Ereignis wird wie beim reinen Storno verworfen — nur die Neubuchung wird bestätigt.
    oldTermin.pullDomainEvents();

    List<BuchungId> gebucht = BuchungsvorgangService.createdBuchungen(newTermin);
    domainEvents.publish(new BuchungenConfirmed(gebucht, Reason.UMBUCHUNG));
    return newId.value();
  }
}
