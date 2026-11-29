package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A row of the link table {@code sprechtage_klassen}: the participation of a Klasse in a Sprechtag.
 *
 * <p>More than the id of the Klasse does not stand here and should not stand here — the name of the
 * Klasse belongs to the Schulorganisation and is read through its port, not joined in (ADR 0003).
 * The back reference {@code sprechtag_id} is set by Spring Data JDBC from the membership in the
 * aggregate.
 */
@Table("sprechtage_klassen")
record SprechtagKlasseRow(UUID klasseId) {}
