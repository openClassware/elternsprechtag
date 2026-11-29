package de.openclassware.elternsprechtag.schulorganisation.application.service;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Faecher;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Klassen;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrkraefte;
import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Führt die Schreibvorgänge der Stammdatenpflege aus: laden, das Aggregat entscheiden lassen,
 * speichern.
 *
 * <p>Jede Methode fasst genau ein Aggregat an. Das ist keine Bescheidenheit, sondern die Regel: Ein
 * Vorgang, der zwei Wurzeln in einer Transaktion änderte, bräuchte eine Begründung wie ADR 0005 —
 * und hier gibt es keine. Ein Lehrauftrag prüft deshalb auch nicht nach, ob es seine Lehrkraft
 * wirklich gibt; das tun die Fremdschlüssel der Datenbank.
 */
@RequiredArgsConstructor
@Service
class MaintainStammdatenService implements MaintainStammdaten {

  private final Lehrkraefte lehrkraefte;
  private final Klassen klassen;
  private final Faecher faecher;
  private final Lehrauftraege lehrauftraege;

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
  public UUID lehrauftragErteilen(UUID lehrkraftId, UUID klasseId, UUID fachId) {
    Lehrauftrag lehrauftrag =
        Lehrauftrag.erteilen(
            LehrkraftId.of(lehrkraftId), KlasseId.of(klasseId), FachId.of(fachId));
    lehrauftraege.save(lehrauftrag);
    return lehrauftrag.id().value();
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
    return new StammdatumNotFoundException(type + " nicht gefunden: " + id);
  }
}
