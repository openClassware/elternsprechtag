package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungCreated;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchungsziel;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.Notiz;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * The shared mechanics behind every way that commits a Buchungsvorgang — today {@code
 * BuchenService} (submit by the Eltern) and {@code NachtragenService} (Nachtragen by the
 * Organizer), both with their own preconditions in front.
 *
 * <p>This is the <b>only</b> place in the project that changes several aggregates in one
 * transaction. N Wünsche for Termine mean N Slots with N different Lehrkräfte, hence N {@link
 * Termin} aggregates; that a Familie does not end up with two Termine and two rejections is a
 * product decision. The breach of the rule "one transaction, one aggregate" is named and justified
 * in ADR 0005 — it explicitly names the Nachtragen by the Organizer, too.
 *
 * <p>The mechanism: every aggregate is saved immediately so that a version conflict occurs here in
 * the {@code try} and not only on commit. The check itself lies in the aggregate ({@link
 * Termin#buchen}); a conflict at the optimistic lock is the same case to the domain and becomes a
 * {@link TerminVergebenException}.
 *
 * <p>The domain events are pulled from the aggregates and only bundled at the end into <em>one</em>
 * {@link BuchungenConfirmed} — a Familie with four Termine gets one mail. If the transaction rolls
 * back, there is never any bundling or publishing.
 *
 * <p>No base class, no inheritance: the callers call this service just like any other collaborator.
 * Deliberately not {@code @Transactional} — the transaction boundary belongs to the use case, which
 * also enforces its own precondition (e.g. Zeitkonflikt check or check for veröffentlicht) within
 * the same transaction.
 */
@RequiredArgsConstructor
@Service
class BuchungsvorgangService {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final Lehrauftraege lehrauftraege;
  private final DomainEvents domainEvents;

  /** A single Termin asked for, regardless of the port through which it came in. */
  record Wunsch(UUID lehrauftragId, UUID terminId, String notiz) {}

  /**
   * The Sprechtage of the Termine asked for, one per Wunsch — so that every caller can ask the
   * aggregate about its own precondition before anything is written. Loading the same Sprechtag
   * several times is accepted: a Buchungsvorgang carries few Wünsche.
   */
  List<Sprechtag> sprechtageOf(List<Wunsch> wuensche) {
    List<Sprechtag> loaded = new ArrayList<>();
    for (Wunsch wunsch : wuensche) {
      Termin termin =
          termine
              .load(TerminId.of(wunsch.terminId()))
              .orElseThrow(
                  () -> new IllegalArgumentException("Termin not found: " + wunsch.terminId()));
      loaded.add(
          sprechtage
              .load(termin.sprechtag())
              .orElseThrow(
                  () ->
                      new IllegalStateException(
                          "Termin without a Sprechtag: " + termin.id().value())));
    }
    return loaded;
  }

  /**
   * Loads every Termin asked for exactly once and rejects the Buchungsvorgang as soon as two
   * Wünsche fall on the same time of day — statements about several {@link Termin}e cannot be made
   * by any single aggregate, that is why the check sits here instead of in {@link Termin#buchen}.
   * Applies only within this one Buchungsvorgang; two Familien in separate Buchungsvorgänge may
   * choose the same time of day with different Lehrkräfte.
   */
  List<Termin> loadAndCheckZeitkonflikt(List<Wunsch> wuensche) {
    List<Termin> loaded = new ArrayList<>();
    Set<LocalTime> timesOfDay = new HashSet<>();
    for (Wunsch wunsch : wuensche) {
      TerminId terminId = TerminId.of(wunsch.terminId());
      Termin termin =
          termine
              .load(terminId)
              .orElseThrow(
                  () -> new IllegalArgumentException("Termin not found: " + wunsch.terminId()));
      if (!timesOfDay.add(termin.timeRange().timeOfDay())) {
        throw new ZeitkonfliktException(
            "Two Wünsche of this Buchungsvorgang fall on the same time of day: "
                + termin.timeRange().timeOfDay());
      }
      loaded.add(termin);
    }
    return loaded;
  }

  /**
   * Commits the Buchungsvorgang as N Buchungen — all or nothing — and at the end publishes exactly
   * one bundled {@link BuchungenConfirmed}, provided at least one Buchung came into being. {@code
   * loaded} must come from {@link #loadAndCheckZeitkonflikt(List)} of the same Buchungsvorgang, in
   * the same order as {@code wuensche}.
   */
  int commit(Familie familie, List<Wunsch> wuensche, List<Termin> loaded) {
    LocalDateTime now = LocalDateTime.now();
    List<BuchungId> gebucht = new ArrayList<>();
    try {
      for (int i = 0; i < wuensche.size(); i++) {
        Wunsch wunsch = wuensche.get(i);
        Termin termin = loaded.get(i);
        termin.buchen(
            familie, buchungsziel(wunsch), Notiz.ofNullable(wunsch.notiz()).orElse(null), now);
        // Save immediately so that a version conflict occurs here and not only on commit, where no
        // catch could translate it into TerminVergebenException any more.
        termine.save(termin);
        gebucht.addAll(createdBuchungen(termin));
      }
    } catch (OptimisticLockingFailureException conflict) {
      // The same Slot was gebucht by two Familien at the same time — the same case to the domain.
      throw new TerminVergebenException("A selected Termin has just become vergeben.");
    }
    if (!gebucht.isEmpty()) {
      // Submit by the Eltern and Nachtragen by the Organizer are the same reason — both list the
      // complete Buchungsvorgang. The Umbuchen does not build its domain event through this service
      // because it mixes Storno and new Buchung in one go (see UmbuchenService).
      domainEvents.publish(new BuchungenConfirmed(gebucht, Reason.BUCHUNG));
    }
    return gebucht.size();
  }

  /**
   * Freezes the Lehrauftrag into the Buchungsziel. From here on the Buchung is independent of the
   * Stammdaten; the {@link LehrauftragId} only stays as a trace of origin.
   */
  private Buchungsziel buchungsziel(Wunsch wunsch) {
    LehrauftragId lehrauftragId = LehrauftragId.of(wunsch.lehrauftragId());
    LehrauftragData lehrauftrag =
        lehrauftraege
            .load(lehrauftragId)
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Lehrauftrag not found: " + wunsch.lehrauftragId()));
    return new Buchungsziel(
        lehrauftrag.id(),
        lehrauftrag.lehrkraft(),
        lehrauftrag.displayName(),
        lehrauftrag.kuerzel(),
        lehrauftrag.klasse(),
        lehrauftrag.fach());
  }

  /**
   * Pulls from the aggregate what it raised and keeps the Buchung ids. Pulling happens exactly once
   * — the buffer is empty afterwards, and only because of that does the Buchungsvorgang bundle
   * every Buchung once.
   *
   * <p>Package-visible instead of private: {@code UmbuchenService} mixes Storno and new Buchung in
   * one go and needs the same pulling for its own bundled domain event.
   */
  static List<BuchungId> createdBuchungen(Termin termin) {
    List<BuchungId> ids = new ArrayList<>();
    for (DomainEvent domainEvent : termin.pullDomainEvents()) {
      if (domainEvent instanceof BuchungCreated created) {
        ids.add(created.buchung());
      }
    }
    return ids;
  }
}
