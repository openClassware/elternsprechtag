package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Stornieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes a Buchung back — the counter-movement to the Buchen and the way on which several cases of
 * the coverage benchmark rest: Storno for Eltern by call, duplicates, typing errors in the address,
 * deletion requests before the Sprechtag. For the latter, {@code angabenEntfernen} drops the
 * Angaben of the Familie in the same go, at the same Termin (Issue #129).
 *
 * <p>The operation <b>sends nothing</b>. The aggregate does raise {@code BuchungStorniert}; it is
 * pulled here and discarded instead of being published through the domain event port. The decision
 * stands in {@link Stornieren} and is part of the contract — a Storno mail would be the third
 * purpose of the address of the Eltern and would need an ADR of its own (ADR 0002).
 *
 * <p>Three preconditions, each with its own exception: the Buchung exists, it is the
 * <em>active</em> Buchung of its Termin, and its Sprechtag is veröffentlicht. The last one belongs
 * here and not merely in the user interface — the Auswertung route is reachable by URL for every
 * Sprechtag status.
 */
@RequiredArgsConstructor
@Service
class StornierenService implements Stornieren {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final PseudonymProvider pseudonymProvider;

  @Override
  @Transactional
  public void stornieren(UUID buchungId, boolean angabenEntfernen) {
    BuchungId id = BuchungId.of(buchungId);
    Termin termin =
        termine
            .loadByBuchung(id)
            .orElseThrow(
                () -> new BuchungNotFoundException("Buchung not found: " + buchungId));

    // The Sprechtag is only read, only the Termin is changed — the rule "one transaction, one
    // aggregate" is upheld.
    Sprechtag sprechtag =
        sprechtage
            .load(termin.sprechtag())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Termin without a Sprechtag: " + termin.id().value()));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      throw new SprechtagNotVeroeffentlichtException(
          "Storno only at a veröffentlichter Sprechtag, not at " + sprechtag.status());
    }

    // The aggregate's stornieren is idempotent — it has no reason to complain about a second call.
    // Here there is one: after the Storno another Familie may hold a Buchung of the Slot, and a
    // second click from an old browser tab should not silently pass over that. Therefore only what
    // is the active Buchung right now is storniert.
    Optional<Buchung> active = termin.activeBuchung();
    if (active.isEmpty() || !active.get().id().equals(id)) {
      throw new BuchungAlreadyStorniertException(
          "Buchung is not the active Buchung of its Termin: " + buchungId);
    }

    termin.stornieren(id);
    if (angabenEntfernen) {
      // The same aggregate, the same transaction: storniert without entfernte Angaben does not
      // exist as an intermediate state if the Familie demanded the deletion (Issue #129).
      termin.angabenEntfernen(id, pseudonymProvider.newRun(), LocalDateTime.now(), true);
    }
    try {
      // Save immediately, following the pattern from the Buchen: a version conflict should occur
      // here and not only on commit, where no catch could translate it any more.
      termine.save(termin);
    } catch (OptimisticLockingFailureException conflict) {
      // Two Organizer tabs called stornieren on the same row at the same time — to the domain the
      // same case as the second click above, only noticed a little later. Without this translation
      // the Organizer would face Vaadin's error page instead of a reason.
      throw new BuchungAlreadyStorniertException(
          "Buchung has just been changed from elsewhere: " + buchungId);
    }
    // Pulled and discarded: the Storno notifies nobody. Without pulling here, what was raised would
    // stay in the buffer of an aggregate that is used up anyway — the line stands here so that the
    // intention is visible and does not look like an oversight.
    termin.pullDomainEvents();
  }
}
