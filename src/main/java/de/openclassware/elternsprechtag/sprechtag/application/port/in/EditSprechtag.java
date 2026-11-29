package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.RahmenFrozenException;
import de.openclassware.elternsprechtag.sprechtag.domain.StatusTransitionException;
import java.util.Optional;
import java.util.UUID;

/**
 * Use Case: einen bestehenden Sprechtag bearbeiten — Formular laden und zurückschreiben.
 *
 * <p>Was sich dabei noch ändern lässt, entscheidet das Aggregat: Titel, Ort, Hinweistext,
 * Schulkontakt, Erinnerungsvorlauf und Anmeldefrist bis zum Endzustand, Datum, Zeitfenster,
 * Slot-Dauer und Klassen nur im Entwurf. Das Zugangs-Token nie.
 */
public interface EditSprechtag {

  /** Leeres Optional, wenn der Sprechtag nicht existiert. */
  Optional<SprechtagForm> loadForm(UUID id);

  /**
   * Schreibt das Formular zurück. Der Status bleibt, wie er ist — gewechselt wird ausschließlich
   * über die dafür vorgesehenen Use Cases.
   *
   * @throws RahmenFrozenException bei einer Änderung an der Zeitstruktur eines
   *     veröffentlichten Sprechtags
   * @throws StatusTransitionException an einem abgesagten oder abgeschlossenen Sprechtag
   */
  void edit(UUID id, SprechtagForm form);
}
