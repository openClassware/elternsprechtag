package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Signals the attempt to change the Rahmen of a veröffentlichter Sprechtag — date, Zeitfenster,
 * Slotdauer or the list of participating Klassen.
 *
 * <p>It is from exactly these four Angaben that the Termine come into being at the Veröffentlichen.
 * Whoever changes them afterwards only changes the display: the Termine stay where they are, the
 * Eltern hold times of day in their hands that no longer apply, and a Klasse added later would
 * never get Termine (`ABDECKUNG.md` lines 87–89). The freezing is at the same time the
 * implementation of the product decision not to move a Sprechtag (`ABDECKUNG.md` lines 324 ff.):
 * whoever really has to change the times has to absagen it and create a new one.
 */
public class RahmenFrozenException extends RuntimeException {

  public RahmenFrozenException(String message) {
    super(message);
  }
}
