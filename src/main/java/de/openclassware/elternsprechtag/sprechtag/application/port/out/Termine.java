package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.util.List;
import java.util.Optional;

/**
 * Aggregate repository of the Termin: loads and saves whole aggregates together with their
 * Buchungen — the write path into the database. Read models go the other way, through the query
 * ports.
 */
public interface Termine {

  Optional<Termin> load(TerminId id);

  /**
   * The Termin aggregate this Buchung belongs to. The Buchung is an inner entity and has no
   * repository of its own — whoever wants to change it needs its root. Of a Buchung row the user
   * interface only knows its id; the way back to the aggregate goes through this port.
   */
  Optional<Termin> loadByBuchung(BuchungId buchung);

  /**
   * Writes the whole aggregate. Returns nothing: the caller deliberately keeps the aggregate they
   * changed in their hands — together with its domain events not pulled yet.
   *
   * <p><b>An aggregate is used up after saving.</b> The adapter raises the version in the database,
   * the aggregate carries it immutably; its state is thereby outdated. A second {@code save} of the
   * same instance therefore reports a version conflict, even if nobody came in between. Whoever
   * wants to go on working after saving loads anew.
   *
   * <p>That is intention and not mere economy: an aggregate that carries its version forward itself
   * blurs who holds the truth about the stored state. The call is thereby less convenient, but
   * unambiguous.
   *
   * @throws org.springframework.dao.OptimisticLockingFailureException if the Termin has been
   *     changed since loading
   */
  void save(Termin termin);

  /** Saves several fresh aggregates — the creating of the Termine at the Veröffentlichen. */
  void saveAll(List<Termin> termine);

  /**
   * Whether the Termine for this Sprechtag have already been created. Makes their creation
   * idempotent.
   */
  boolean existFor(SprechtagId sprechtag);

  /**
   * Whether a Buchung was ever made at this Sprechtag — stornierte Buchungen count too: the
   * Benachrichtigung went out all the same. The answer decides whether the Veröffentlichung can
   * still be taken back.
   */
  boolean wasGebucht(SprechtagId sprechtag);

  /**
   * Discards the created Termine of a Sprechtag — the countermove to their creation when a
   * Veröffentlichung is taken back.
   *
   * <p>Expressly only for Termine without a Buchung: whether that holds is decided by the use case
   * through {@link #wasGebucht(SprechtagId)} before it comes here.
   */
  void deleteFor(SprechtagId sprechtag);
}
