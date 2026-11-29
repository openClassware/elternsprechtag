package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data JDBC repository of the Klasse aggregate: one repository per aggregate root. Visible
 * only inside the persistence adapter; to the outside, the port is what counts.
 */
interface KlasseRows extends CrudRepository<KlasseRow, UUID> {}
