package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The state of a Buchung. {@code STORNIERT} is deliberately not called {@code ABGESAGT}: a Buchung
 * is storniert, a Sprechtag is abgesagt (ADR 0003).
 */
public enum BuchungStatus {
  ZUGESAGT,
  STORNIERT
}
