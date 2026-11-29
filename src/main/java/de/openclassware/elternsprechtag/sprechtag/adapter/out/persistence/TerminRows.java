package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JDBC repository of the Termin aggregate: one repository per aggregate root, saving
 * writes the whole aggregate, loading loads it whole. Visible only within the persistence adapter —
 * to the outside the port {@code Termine} applies.
 */
interface TerminRows extends CrudRepository<TerminRow, UUID> {

  /**
   * Whether the Termine for this Sprechtag have already been created. Deliberately as a count
   * instead of a derived {@code existsBy} name: the adapter should show the one statement it
   * executes.
   */
  @Query("select count(*) from termin where sprechtag_id = :sprechtagId")
  long countForSprechtag(@Param("sprechtagId") UUID sprechtagId);

  /**
   * The id of the Termin on which this Buchung hangs. Deliberately only the id: a select of its own
   * could not bring along the {@code @MappedCollection} of the root, the aggregate is therefore
   * loaded afterwards in the normal way through {@code findById}.
   */
  @Query("select b.termin_id from buchungen b where b.id = :buchungId")
  Optional<UUID> findTerminIdByBuchung(@Param("buchungId") UUID buchungId);

  /**
   * How many Buchungen there ever were at this Sprechtag — including stornierte. The question is
   * not "is anything vergeben" but "does someone already hold something in their hands"; a
   * stornierte Buchung is just as much a yes to that.
   */
  @Query(
      """
      select count(*)
        from buchungen b
        join termin t on t.id = b.termin_id
       where t.sprechtag_id = :sprechtagId
      """)
  long countBuchungenForSprechtag(@Param("sprechtagId") UUID sprechtagId);

  /**
   * Discards the Termine of a Sprechtag. Deliberately as a statement and not as {@code
   * deleteAll(...)} over loaded aggregates: it is roughly 600 rows, and there is nothing to weigh
   * up — with the Veröffentlichung taken back they lose their basis.
   *
   * <p>There must not be any Buchungen on them at this point; the use case checks that beforehand
   * through {@link #countBuchungenForSprechtag(UUID)}. If there were any after all, the deletion
   * would fail at the foreign key — loudly and not silently.
   */
  @Modifying
  @Query("delete from termin where sprechtag_id = :sprechtagId")
  void deleteForSprechtag(@Param("sprechtagId") UUID sprechtagId);
}
