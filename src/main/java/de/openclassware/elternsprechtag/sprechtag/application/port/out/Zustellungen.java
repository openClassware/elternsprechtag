package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.Zustellung;
import java.util.List;

/**
 * Aggregate repository of the {@link Zustellung}: the write path for the outcome of a message.
 * Reading goes through {@link BuchungQueries}, together with the Angaben of the Buchung.
 */
public interface Zustellungen {

  /**
   * Writes the Zustellungen. An existing row of the same Buchung and type is replaced — a new
   * message overwrites the outcome of the previous one.
   */
  void save(List<Zustellung> zustellungen);
}
