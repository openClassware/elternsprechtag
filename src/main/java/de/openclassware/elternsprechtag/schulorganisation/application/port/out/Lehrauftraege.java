package de.openclassware.elternsprechtag.schulorganisation.application.port.out;

import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import java.util.Optional;

/**
 * Aggregate repository of the Lehraufträge. See {@link Lehrkraefte} for the common guarantees.
 *
 * <p>Not to be confused with the port of the same name in the Sprechtag context: that one reads
 * what this context hands out through its {@code port/in}. Here is where writing happens.
 */
public interface Lehrauftraege {

  Optional<Lehrauftrag> load(LehrauftragId id);

  /**
   * Writes the aggregate.
   *
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException if the triple (Lehrkraft, Klasse, Fach)
   *     already exists among the <b>active</b> Lehraufträge — the uniqueness stands as a partial
   *     index in the database, not as an invariant in the aggregate. Stillgelegte Lehraufträge do
   *     not stand in its way: the same triple may be erteilt again in the next school year.
   */
  void save(Lehrauftrag lehrauftrag);
}
