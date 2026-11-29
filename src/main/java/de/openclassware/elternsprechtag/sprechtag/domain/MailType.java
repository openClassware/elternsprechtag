package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * The four messages a Familie can get about their Buchung — each one a binding of the Eltern
 * address to a purpose (ADR 0001, 0002, 0006). An Umbuchen or Nachtragen sends a
 * Buchungsbestätigung too; the reason changes the text, not the type.
 */
public enum MailType {
  BESTAETIGUNG,
  ERINNERUNG,
  ABSAGE,
  AUSFALL
}
