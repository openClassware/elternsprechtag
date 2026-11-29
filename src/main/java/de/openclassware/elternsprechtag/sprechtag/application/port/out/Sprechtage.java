package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.Optional;

/**
 * Aggregate repository of the Sprechtag: loads and saves whole aggregates — the write path into the
 * database. Read models go the other way, through {@link SprechtagQueries}.
 */
public interface Sprechtage {

  Optional<Sprechtag> load(SprechtagId id);

  /**
   * The Sprechtag behind a Zugangs-Link. Belongs here and not to the queries: the access decides
   * whether a Buchung may be made at all, and this question is answered at the aggregate.
   */
  Optional<Sprechtag> loadByAccessToken(AccessToken token);

  /**
   * Writes the whole aggregate. Returns nothing: the caller keeps the aggregate they changed in
   * their hands — together with its domain events not pulled yet.
   *
   * <p><b>An aggregate is used up after saving</b> (as with {@link Termine}): the adapter raises
   * the version in the database, the aggregate carries it immutably. Whoever wants to go on working
   * loads anew.
   *
   * @throws org.springframework.dao.OptimisticLockingFailureException if the Sprechtag has been
   *     changed since loading
   */
  void save(Sprechtag sprechtag);

  /**
   * Deletes the whole aggregate — only for the Entwurf; whether it is one is decided by the
   * aggregate beforehand. Checked against the loaded version like {@link #save}: what has been
   * veröffentlicht or changed since loading stays.
   *
   * @throws org.springframework.dao.OptimisticLockingFailureException if the Sprechtag has been
   *     changed or deleted since loading
   */
  void delete(Sprechtag sprechtag);
}
