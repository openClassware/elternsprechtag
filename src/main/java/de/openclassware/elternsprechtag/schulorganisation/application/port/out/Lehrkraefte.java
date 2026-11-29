package de.openclassware.elternsprechtag.schulorganisation.application.port.out;

import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;
import java.util.Optional;

/**
 * Aggregate repository of the Lehrkräfte: loads and saves whole aggregates — the write path into
 * the database. The read side goes the other way, through {@link StammdatenQueries} (ADR 0003).
 */
public interface Lehrkraefte {

  Optional<Lehrkraft> load(LehrkraftId id);

  /**
   * Writes the aggregate. As everywhere in this project it is <b>used up</b> afterwards: the
   * adapter raises the version in the database, the aggregate carries it immutably. Whoever wants
   * to go on working loads anew.
   *
   * @throws org.springframework.dao.OptimisticLockingFailureException if the Lehrkraft has been
   *     changed since loading
   */
  void save(Lehrkraft lehrkraft);
}
