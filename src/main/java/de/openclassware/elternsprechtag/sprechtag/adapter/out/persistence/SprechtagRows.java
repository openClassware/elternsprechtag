package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data JDBC repository of the Sprechtag aggregate: one repository per aggregate root, saving
 * writes the whole aggregate, loading loads it whole. Visible only within the persistence adapter —
 * to the outside the port {@code Sprechtage} applies.
 */
interface SprechtagRows extends CrudRepository<SprechtagRow, UUID> {

  /**
   * The Sprechtag behind a Zugangs-Link. Written as a derived query because only then does Spring
   * Data JDBC load the child rows (the Klassen) along — handwritten SQL would be closer to the
   * style of the query adapters, but would return half an aggregate here.
   */
  Optional<SprechtagRow> findByAccessToken(String accessToken);
}
