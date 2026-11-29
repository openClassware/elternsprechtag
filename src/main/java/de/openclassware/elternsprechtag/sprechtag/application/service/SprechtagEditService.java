package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.DuplicateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.EditSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Loeschen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotLoeschbarException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Anlegen, Bearbeiten und Duplizieren eines Sprechtags — die Schreibseite des Bearbeiten-Formulars
 * —, dazu das Löschen, mit dem ein versehentlich angelegter Entwurf wieder verschwindet (#132).
 *
 * <p>Hier steht <b>keine</b> Regel darüber, was sich noch ändern lässt: Der Service reicht das
 * Formular an das Aggregat weiter und lässt es entscheiden. Genau daran lag es, dass Zeitfenster,
 * Slot-Dauer und Klassenliste bisher auch nach dem Veröffentlichen überschrieben wurden — der alte
 * Service setzte sie ungeprüft.
 *
 * <p>Der Status wird hier nie gewechselt. Das Speichern eines Formulars hat mit dem Lebenszyklus
 * nichts zu tun; dass es ihn früher mitgesetzt hat, war der Weg, auf dem sich ein abgesagter
 * Sprechtag wiederbeleben ließ (`ABDECKUNG.md` Z. 93).
 */
@RequiredArgsConstructor
@Service
class SprechtagEditService
    implements CreateSprechtag, EditSprechtag, DuplicateSprechtag, Loeschen {

  private final Sprechtage sprechtage;
  private final Veroeffentlichen veroeffentlichen;

  @Override
  @Transactional
  public UUID create(SprechtagForm form) {
    Sprechtag sprechtag =
        Sprechtag.createEntwurf(
            form.getTitle(),
            form.getLocation(),
            form.getDescription(),
            FormValues.schulkontakt(form),
            FormValues.date(form),
            FormValues.zeitfenster(form),
            FormValues.slotdauer(form),
            FormValues.klassen(form),
            FormValues.erinnerungLeadTime(form),
            FormValues.anmeldefrist(form));
    sprechtage.save(sprechtag);
    return sprechtag.id().value();
  }

  @Override
  @Transactional
  public Veroeffentlichen.Result createAndVeroeffentlichen(SprechtagForm form) {
    return veroeffentlichen.veroeffentlichen(create(form));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<SprechtagForm> loadForm(UUID id) {
    return sprechtage.load(SprechtagId.of(id)).map(FormValues::toForm);
  }

  @Override
  @Transactional
  public void edit(UUID id, SprechtagForm form) {
    Sprechtag sprechtag = load(id);
    sprechtag.changeDetails(
        form.getTitle(),
        form.getLocation(),
        form.getDescription(),
        FormValues.schulkontakt(form));
    sprechtag.changeErinnerungLeadTime(FormValues.erinnerungLeadTime(form));
    sprechtag.changeAnmeldefrist(FormValues.anmeldefrist(form));
    sprechtag.defineRahmen(
        FormValues.date(form),
        FormValues.zeitfenster(form),
        FormValues.slotdauer(form),
        FormValues.klassen(form));
    sprechtage.save(sprechtag);
  }

  @Override
  @Transactional
  public UUID duplicate(UUID id) {
    Sprechtag copy = load(id).duplicate();
    sprechtage.save(copy);
    return copy.id().value();
  }

  @Override
  @Transactional
  public void loeschen(UUID id) {
    Optional<Sprechtag> loaded = sprechtage.load(SprechtagId.of(id));
    if (loaded.isEmpty()) {
      // Ein zweiter Tab oder ein Doppelklick war schneller — der Entwurf ist weg, wie gewollt.
      return;
    }
    Sprechtag sprechtag = loaded.get();
    sprechtag.requireLoeschbar();
    try {
      sprechtage.delete(sprechtag);
    } catch (OptimisticLockingFailureException conflict) {
      // Zwischen Laden und Entfernen hat ein anderes Fenster den Sprechtag verändert — vielleicht
      // veröffentlicht. Fachlich derselbe Fall wie der veraltete Menüeintrag, nur einen Takt später
      // bemerkt; gelöscht wird nichts, was der Organizer so nicht vor Augen hatte.
      throw new SprechtagNotLoeschbarException(
          "Sprechtag wurde soeben von anderer Stelle verändert: " + id);
    }
  }

  private Sprechtag load(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow(() -> new IllegalArgumentException("Sprechtag nicht gefunden: " + id));
  }
}
