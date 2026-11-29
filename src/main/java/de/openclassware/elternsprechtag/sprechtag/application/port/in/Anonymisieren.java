package de.openclassware.elternsprechtag.sprechtag.application.port.in;

/**
 * Use case: anonymisieren the data of the Buchungen of a Sprechtag after expiry of the
 * Aufbewahrungsfrist (Issue #126). No button for the Organizer — a deletion deadline that hangs on
 * a manual action is no deadline. The run is triggered exclusively by the daily {@code @Scheduled}
 * trigger.
 */
public interface Anonymisieren {

  /**
   * One run of the daily Anonymisierung scheduler: for every Sprechtag whose Aufbewahrungsfrist has
   * passed, counted from the end time, the name of the Eltern, the name of the Schüler and the
   * e-mail of every Buchung are replaced with Pseudonyme and the Notiz is emptied; after that the
   * Sprechtag gets its {@code anonymisiertAm} record. Buchung and Termin stay — the utilization is
   * the knowledge from which the next Sprechtag is planned.
   *
   * @return how many Sprechtage were anonymisiert in this run
   */
  int anonymisieren();
}
