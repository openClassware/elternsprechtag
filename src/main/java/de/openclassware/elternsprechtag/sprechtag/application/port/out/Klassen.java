package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import java.util.List;
import java.util.UUID;

/**
 * The second look into the Schulorganisation, beside {@link Lehrauftraege}: the Klassen a Sprechtag
 * selects its participants from. Read, never written — the dependency is one-sided (ADR 0003).
 *
 * <p>That the names of the Klassen come through a port of their own instead of through a join is
 * the price for no SQL going across the context boundary. A school has dozens of Klassen; the costs
 * are negligible.
 */
public interface Klassen {

  /**
   * The Klassen a Sprechtag can invite — ascending by name. A stillgelegte Klasse is not among
   * them.
   */
  List<KlasseData> selectable();

  /**
   * All Klassen, <b>including stillgelegte</b>, ascending by name — to resolve the names that hang
   * on an existing Sprechtag. A veröffentlichter Sprechtag has invited its Klassen; that one of
   * them has been stillgelegt in the meantime must not take the name away from it.
   */
  List<KlasseData> all();

  record KlasseData(UUID id, String name) {}
}
