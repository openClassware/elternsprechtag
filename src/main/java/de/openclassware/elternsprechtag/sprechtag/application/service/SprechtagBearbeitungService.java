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
class SprechtagBearbeitungService
    implements CreateSprechtag, EditSprechtag, DuplicateSprechtag, Loeschen {

  private final Sprechtage sprechtage;
  private final Veroeffentlichen veroeffentlichen;

  @Override
  @Transactional
  public UUID create(SprechtagForm formular) {
    Sprechtag sprechtag =
        Sprechtag.createEntwurf(
            formular.getTitle(),
            formular.getLocation(),
            formular.getDescription(),
            Formularwerte.schulkontakt(formular),
            Formularwerte.datum(formular),
            Formularwerte.zeitfenster(formular),
            Formularwerte.slotdauer(formular),
            Formularwerte.klassen(formular),
            Formularwerte.erinnerungsVorlauf(formular),
            Formularwerte.anmeldefrist(formular));
    sprechtage.save(sprechtag);
    return sprechtag.id().value();
  }

  @Override
  @Transactional
  public Veroeffentlichen.Result createAndVeroeffentlichen(SprechtagForm formular) {
    return veroeffentlichen.veroeffentlichen(create(formular));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<SprechtagForm> loadForm(UUID id) {
    return sprechtage.load(SprechtagId.of(id)).map(Formularwerte::zuFormular);
  }

  @Override
  @Transactional
  public void edit(UUID id, SprechtagForm formular) {
    Sprechtag sprechtag = lade(id);
    sprechtag.changeDetails(
        formular.getTitle(),
        formular.getLocation(),
        formular.getDescription(),
        Formularwerte.schulkontakt(formular));
    sprechtag.changeErinnerungLeadTime(Formularwerte.erinnerungsVorlauf(formular));
    sprechtag.changeAnmeldefrist(Formularwerte.anmeldefrist(formular));
    sprechtag.defineRahmen(
        Formularwerte.datum(formular),
        Formularwerte.zeitfenster(formular),
        Formularwerte.slotdauer(formular),
        Formularwerte.klassen(formular));
    sprechtage.save(sprechtag);
  }

  @Override
  @Transactional
  public UUID duplicate(UUID id) {
    Sprechtag kopie = lade(id).duplicate();
    sprechtage.save(kopie);
    return kopie.id().value();
  }

  @Override
  @Transactional
  public void loeschen(UUID id) {
    Optional<Sprechtag> geladen = sprechtage.load(SprechtagId.of(id));
    if (geladen.isEmpty()) {
      // Ein zweiter Tab oder ein Doppelklick war schneller — der Entwurf ist weg, wie gewollt.
      return;
    }
    Sprechtag sprechtag = geladen.get();
    sprechtag.requireLoeschbar();
    try {
      sprechtage.delete(sprechtag);
    } catch (OptimisticLockingFailureException konflikt) {
      // Zwischen Laden und Entfernen hat ein anderes Fenster den Sprechtag verändert — vielleicht
      // veröffentlicht. Fachlich derselbe Fall wie der veraltete Menüeintrag, nur einen Takt später
      // bemerkt; gelöscht wird nichts, was der Organizer so nicht vor Augen hatte.
      throw new SprechtagNotLoeschbarException(
          "Sprechtag wurde soeben von anderer Stelle verändert: " + id);
    }
  }

  private Sprechtag lade(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow(() -> new IllegalArgumentException("Sprechtag nicht gefunden: " + id));
  }
}
