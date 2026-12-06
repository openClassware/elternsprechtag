package de.openclassware.elternsprechtag.schulorganisation.application.service;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Faecher;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Klassen;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrkraefte;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries;
import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carries out the write operations of maintaining the Stammdaten: load, let the aggregate decide,
 * save.
 *
 * <p>Every method touches exactly one aggregate. That is not modesty but the rule: an operation
 * that changed two roots in one transaction would need a justification like ADR 0005 — and there is
 * none here. A Lehrauftrag therefore does not check either whether its Lehrkraft really exists; the
 * foreign keys of the database do that.
 */
@RequiredArgsConstructor
@Service
class MaintainStammdatenService implements MaintainStammdaten {

  private final Lehrkraefte lehrkraefte;
  private final Klassen klassen;
  private final Faecher faecher;
  private final Lehrauftraege lehrauftraege;
  private final StammdatenQueries queries;

  @Override
  @Transactional
  public UUID createLehrkraft(String firstName, String lastName, String kuerzel) {
    Lehrkraft lehrkraft = Lehrkraft.create(firstName, lastName, kuerzel);
    lehrkraefte.save(lehrkraft);
    return lehrkraft.id().value();
  }

  @Override
  @Transactional
  public void updateLehrkraft(UUID id, String firstName, String lastName, String kuerzel) {
    Lehrkraft lehrkraft = loadLehrkraft(id);
    lehrkraft.rename(firstName, lastName, kuerzel);
    lehrkraefte.save(lehrkraft);
  }

  @Override
  @Transactional
  public void lehrkraftStilllegen(UUID id) {
    Lehrkraft lehrkraft = loadLehrkraft(id);
    lehrkraft.stilllegen();
    lehrkraefte.save(lehrkraft);
  }

  @Override
  @Transactional
  public void lehrkraefteStilllegen(List<UUID> ids) {
    // One transaction, as for the Klassen: an unknown id rolls back what came before it.
    ids.forEach(this::lehrkraftStilllegen);
  }

  @Override
  @Transactional
  public void lehrkraftReaktivieren(UUID id) {
    Lehrkraft lehrkraft = loadLehrkraft(id);
    lehrkraft.reaktivieren();
    lehrkraefte.save(lehrkraft);
  }

  @Override
  @Transactional
  public UUID createKlasse(String name) {
    Klasse klasse = Klasse.create(name);
    klassen.save(klasse);
    return klasse.id().value();
  }

  @Override
  @Transactional
  public void updateKlasse(UUID id, String name) {
    Klasse klasse = loadKlasse(id);
    klasse.rename(name);
    klassen.save(klasse);
  }

  @Override
  @Transactional
  public void klasseStilllegen(UUID id) {
    Klasse klasse = loadKlasse(id);
    klasse.stilllegen();
    klassen.save(klasse);
  }

  @Override
  @Transactional
  public void klassenStilllegen(List<UUID> ids) {
    // One transaction: an unknown id rolls back what was stillgelegt before it. A Klasse listed
    // twice is no problem — Stilllegen is idempotent.
    ids.forEach(this::klasseStilllegen);
  }

  @Override
  @Transactional
  public void klasseReaktivieren(UUID id) {
    Klasse klasse = loadKlasse(id);
    klasse.reaktivieren();
    klassen.save(klasse);
  }

  @Override
  @Transactional
  public UUID createFach(String name, String kuerzel) {
    Fach fach = Fach.create(name, kuerzel);
    faecher.save(fach);
    return fach.id().value();
  }

  @Override
  @Transactional
  public void updateFach(UUID id, String name, String kuerzel) {
    Fach fach = loadFach(id);
    fach.rename(name, kuerzel);
    faecher.save(fach);
  }

  @Override
  @Transactional
  public void fachStilllegen(UUID id) {
    Fach fach = loadFach(id);
    fach.stilllegen();
    faecher.save(fach);
  }

  @Override
  @Transactional
  public void faecherStilllegen(List<UUID> ids) {
    // One transaction, as for the Klassen: an unknown id rolls back what came before it.
    ids.forEach(this::fachStilllegen);
  }

  @Override
  @Transactional
  public void fachReaktivieren(UUID id) {
    Fach fach = loadFach(id);
    fach.reaktivieren();
    faecher.save(fach);
  }

  @Override
  @Transactional
  public UUID lehrauftragErteilen(UUID lehrkraftId, UUID klasseId, UUID fachId) {
    Lehrauftrag lehrauftrag =
        Lehrauftrag.erteilen(
            LehrkraftId.of(lehrkraftId), KlasseId.of(klasseId), FachId.of(fachId));
    lehrauftraege.save(lehrauftrag);
    return lehrauftrag.id().value();
  }

  @Override
  @Transactional
  public LehrauftraegeErteilt lehrauftraegeErteilen(
      UUID lehrkraftId, UUID fachId, List<UUID> klasseIds) {
    // The uniqueness stands in the database, but a violation would doom the transaction — so what
    // exists already is read first and skipped.
    Set<UUID> existing =
        queries.lehrauftraegeOfLehrkraft(lehrkraftId).stream()
            .filter(lehrauftrag -> lehrauftrag.fachId().equals(fachId))
            .map(StammdatenQueries.LehrkraftLehrauftragData::klasseId)
            .collect(Collectors.toSet());
    int neu = 0;
    int vorhanden = 0;
    for (UUID klasseId : new LinkedHashSet<>(klasseIds)) {
      if (existing.contains(klasseId)) {
        vorhanden++;
      } else {
        lehrauftragErteilen(lehrkraftId, klasseId, fachId);
        neu++;
      }
    }
    return new LehrauftraegeErteilt(neu, vorhanden);
  }

  @Override
  @Transactional
  public void lehrauftragStilllegen(UUID id) {
    Lehrauftrag lehrauftrag =
        lehrauftraege
            .load(LehrauftragId.of(id))
            .orElseThrow(() -> notFound("Lehrauftrag", id));
    lehrauftrag.stilllegen();
    lehrauftraege.save(lehrauftrag);
  }

  @Override
  @Transactional
  public void lehrauftraegeStilllegen(List<UUID> ids) {
    // One transaction, as for the Klassen: an unknown id rolls back what came before it.
    ids.forEach(this::lehrauftragStilllegen);
  }

  @Override
  @Transactional
  public LehrauftraegeReaktiviert lehrauftraegeReaktivieren(List<UUID> ids) {
    // The check spans four aggregates, so it lies here and not in the Lehrauftrag. A conflict is
    // counted, not thrown: a thrown exception would roll back the ones that did work. An unknown id
    // is a different matter — it throws and undoes everything.
    int reaktiviert = 0;
    int bezugStillgelegt = 0;
    int bereitsAktiv = 0;
    for (UUID id : ids) {
      Lehrauftrag lehrauftrag = loadLehrauftrag(id);
      if (!lehrauftrag.isStillgelegt()) {
        continue; // idempotent: already back (also when listed twice), it is no conflict with itself
      }
      if (bezugStillgelegt(lehrauftrag)) {
        bezugStillgelegt++;
      } else if (lehrauftraege.activeExists(
          lehrauftrag.lehrkraft(), lehrauftrag.klasse(), lehrauftrag.fach())) {
        bereitsAktiv++;
      } else {
        lehrauftrag.reaktivieren();
        lehrauftraege.save(lehrauftrag);
        reaktiviert++;
      }
    }
    return new LehrauftraegeReaktiviert(reaktiviert, bezugStillgelegt, bereitsAktiv);
  }

  /** A missing Bezug counts as stillgelegt — the foreign keys make that a case of corruption. */
  private boolean bezugStillgelegt(Lehrauftrag lehrauftrag) {
    return lehrkraefte.load(lehrauftrag.lehrkraft()).map(Lehrkraft::isStillgelegt).orElse(true)
        || klassen.load(lehrauftrag.klasse()).map(Klasse::isStillgelegt).orElse(true)
        || faecher.load(lehrauftrag.fach()).map(Fach::isStillgelegt).orElse(true);
  }

  private Lehrauftrag loadLehrauftrag(UUID id) {
    return lehrauftraege.load(LehrauftragId.of(id)).orElseThrow(() -> notFound("Lehrauftrag", id));
  }

  private Lehrkraft loadLehrkraft(UUID id) {
    return lehrkraefte.load(LehrkraftId.of(id)).orElseThrow(() -> notFound("Lehrkraft", id));
  }

  private Klasse loadKlasse(UUID id) {
    return klassen.load(KlasseId.of(id)).orElseThrow(() -> notFound("Klasse", id));
  }

  private Fach loadFach(UUID id) {
    return faecher.load(FachId.of(id)).orElseThrow(() -> notFound("Fach", id));
  }

  private static StammdatumNotFoundException notFound(String type, UUID id) {
    return new StammdatumNotFoundException(type + " not found: " + id);
  }
}
