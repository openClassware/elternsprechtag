package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Whether a Slot is offered at all. That is an <em>intention of the Organizer</em> and therefore
 * stored — unlike "vergeben", which follows from the existence of an active Buchung and no longer
 * has a column of its own (ADR 0003, ABDECKUNG.md line 230).
 */
public enum Availability {
  VERFUEGBAR,
  ENTFAELLT
}
