package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.repository.CrudRepository;

/**
 * Spring Data JDBC repository of the Lehrkraft aggregate: one repository per aggregate root.
 * Visible only inside the persistence adapter; to the outside, the port is what counts.
 */
interface LehrkraftRows extends CrudRepository<LehrkraftRow, UUID> {}
