package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * What a {@link BuchungenConfirmed} belongs to — by it the mail side selects its opening building
 * block. An ordinary Nachtragen and a submit by the Eltern are {@link #BUCHUNG}; they list the
 * complete Buchungsvorgang. The Umbuchen is {@link #UMBUCHUNG}: it bundles only the one changed
 * Termin, and the standard text ("Ihre Buchung ist eingegangen") would mislead a Familie with
 * several Termine — they would have to believe the others were gone.
 */
public enum Reason {
  BUCHUNG,
  UMBUCHUNG
}
