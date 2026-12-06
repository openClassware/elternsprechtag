package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data JDBC repository of the Lehrauftrag aggregate: one repository per aggregate root.
 * Visible only inside the persistence adapter; to the outside, the port is what counts.
 */
interface LehrauftragRows extends CrudRepository<LehrauftragRow, UUID> {

  boolean existsByLehrkraftIdAndKlasseIdAndFachIdAndStillgelegtFalse(
      UUID lehrkraftId, UUID klasseId, UUID fachId);
}
