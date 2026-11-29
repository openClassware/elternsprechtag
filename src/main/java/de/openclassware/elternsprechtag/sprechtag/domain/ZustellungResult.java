package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * What the dispatch knows about a message. {@link #ABGESCHICKT} means: the mail server has accepted
 * it — not that it has arrived. A bounce minutes later does not reach the product (Issue #110,
 * evaluation of bounces "darf fehlen").
 */
public enum ZustellungResult {
  ABGESCHICKT,
  FEHLGESCHLAGEN
}
