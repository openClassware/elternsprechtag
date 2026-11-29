package de.openclassware.elternsprechtag.sprechtag.application.port.in;

/**
 * Use case: abschließen Sprechtage — they have taken place, the Auswertung stays readable. There is
 * no Abschluss by hand (#166).
 */
public interface Abschliessen {

  /**
   * One run of the daily Abschluss scheduler (Issue #124): sets every veröffentlichter Sprechtag
   * abgeschlossen whose end time has passed. "The afternoon is over" is established by the machine,
   * not by the Organizer.
   *
   * @return how many Sprechtage were abgeschlossen in this run
   */
  int abschliessenAllPast();
}
