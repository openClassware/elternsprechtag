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
 * Creating, editing and duplicating a Sprechtag — the write side of the edit form —, plus the
 * Löschen with which an Entwurf created by mistake disappears again (#132).
 *
 * <p><b>No</b> rule about what can still be changed stands here: the service passes the form on to
 * the aggregate and lets it decide. That was exactly why Zeitfenster, Slotdauer and the list of
 * Klassen so far were overwritten even after the Veröffentlichen — the old service set them
 * unchecked.
 *
 * <p>The status is never changed here. Saving a form has nothing to do with the lifecycle; that it
 * used to set it along was the way by which an abgesagter Sprechtag could be revived
 * (`ABDECKUNG.md` line 93).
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
      // A second tab or a double click was faster — the Entwurf is gone, as intended.
      return;
    }
    Sprechtag sprechtag = loaded.get();
    sprechtag.requireLoeschbar();
    try {
      sprechtage.delete(sprechtag);
    } catch (OptimisticLockingFailureException conflict) {
      // Between loading and deleting, another window changed the Sprechtag — perhaps set it
      // veröffentlicht. To the domain the same case as the outdated menu entry, only noticed one
      // beat later; nothing is gelöscht that the Organizer did not have before their eyes in that
      // form.
      throw new SprechtagNotLoeschbarException(
          "Sprechtag has just been changed from elsewhere: " + id);
    }
  }

  private Sprechtag load(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow(() -> new IllegalArgumentException("Sprechtag not found: " + id));
  }
}
