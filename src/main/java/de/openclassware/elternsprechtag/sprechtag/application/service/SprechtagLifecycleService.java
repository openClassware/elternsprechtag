package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Absagen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Abschliessen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RevertToEntwurf;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHasBuchungenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The status changes of a Sprechtag: veröffentlichen, absagen, abschließen, reverting.
 *
 * <p>What is allowed is decided by the aggregate — this service only carries out the consequences
 * that lie outside of it: creating the Termine, discarding the Termine, publishing the domain
 * events. The domain events are pulled from the aggregate <em>after</em> saving; if the transaction
 * rolls back, nothing is ever delivered.
 */
@RequiredArgsConstructor
@Slf4j
@Service
class SprechtagLifecycleService
    implements Veroeffentlichen, Absagen, Abschliessen, RevertToEntwurf {

  private final Sprechtage sprechtage;
  private final Termine termine;
  private final CreateTermine createTermine;
  private final DomainEvents domainEvents;
  private final BuchungQueries buchungQueries;
  private final SprechtagQueries sprechtagQueries;
  private final SprechtagAbschlussService abschluss;

  @Override
  @Transactional
  public Result veroeffentlichen(UUID id) {
    Sprechtag sprechtag = load(id);
    sprechtag.veroeffentlichen();
    sprechtage.save(sprechtag);
    // Only after saving: creating the Termine loads the Sprechtag again and should find it
    // veröffentlicht — an aggregate is used up after saving.
    int createdTermine = createTermine.createTermine(id);
    publish(sprechtag.pullDomainEvents());
    // Do not refuse, report: the Organizer should see that the link does not accept Buchungen, and
    // be able to adjust the Anmeldefrist in the form — or deliberately only nachtragen.
    return new Result(createdTermine, !sprechtag.acceptsElternBuchungen(LocalDateTime.now()));
  }

  @Override
  @Transactional
  public void absagen(UUID id) {
    Sprechtag sprechtag = load(id);
    sprechtag.absagen();
    sprechtage.save(sprechtag);
    publish(sprechtag.pullDomainEvents());
  }

  @Override
  @Transactional(readOnly = true)
  public long countAffectedEmpfaenger(UUID id) {
    return buchungQueries.countActiveEmpfaenger(SprechtagId.of(id));
  }

  /**
   * Deliberately without an enclosing transaction: every Sprechtag is set abgeschlossen on its own
   * in {@link SprechtagAbschlussService}, an error at one leaves the others in place — the next run
   * catches up on it. The Abschluss raises no domain event; the Aufbewahrungsfrist (#126) runs from
   * {@link Sprechtag#endTime()}, not from this status change.
   */
  @Override
  public int abschliessenAllPast() {
    LocalDateTime now = LocalDateTime.now();
    int abgeschlossen = 0;
    for (SprechtagId id : sprechtagQueries.abschlussCandidates(now.toLocalDate())) {
      try {
        if (abschluss.abschliessenIfPast(id, now)) {
          abgeschlossen++;
        }
      } catch (OptimisticLockingFailureException conflict) {
        // The Organizer called abschließen by hand or absagen at the same moment — to be expected.
        log.warn("Abschluss of Sprechtag {} skipped: changed at the same time", id.value());
      } catch (RuntimeException e) {
        log.error("Abschluss of Sprechtag {} failed", id.value(), e);
      }
    }
    return abgeschlossen;
  }

  @Override
  @Transactional
  public void revertToEntwurf(UUID id) {
    SprechtagId sprechtagId = SprechtagId.of(id);
    Sprechtag sprechtag = load(id);
    // Whether anything was gebucht stands in the Termin aggregates; the answer goes into the
    // aggregate as a question, the decision is made there.
    sprechtag.revertToEntwurf(termine.wasGebucht(sprechtagId));
    sprechtage.save(sprechtag);
    // With the Veröffentlichung the Termine lose their basis. To leave them would mean coming
    // across Slots at the next Veröffentlichen that belong to an old Rahmen — creating the Termine
    // is idempotent and would then not create anything new at all.
    try {
      termine.deleteFor(sprechtagId);
    } catch (DataIntegrityViolationException gebucht) {
      // Between the question above and the deletion here there is no lock over the Termine: a
      // Familie may have gebucht at exactly this moment. The foreign key catches that — and to the
      // domain it is the same case, so the Organizer gets the same answer.
      throw new SprechtagHasBuchungenException(
          "A Buchung has just been made at this Sprechtag. It can no longer be reverted to an "
              + "Entwurf — whoever cannot hold it has to absagen it.");
    }
    publish(sprechtag.pullDomainEvents());
  }

  private void publish(List<DomainEvent> raised) {
    raised.forEach(domainEvents::publish);
  }

  private Sprechtag load(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow(() -> new IllegalArgumentException("Sprechtag not found: " + id));
  }
}
