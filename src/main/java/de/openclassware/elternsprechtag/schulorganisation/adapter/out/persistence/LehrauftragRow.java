package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Persistence model of the Lehrauftrag. See {@link LehrkraftRow} for the common conventions.
 *
 * <p>The three references stand here as bare foreign key columns and not as
 * {@code AggregateReference}: Spring Data JDBC would not make a different SQL statement out of it,
 * and the typing lies in the aggregate anyway. {@code lehrer_id} is called that because the table
 * is called {@code lehrer}.
 */
@Table("lehrauftrag")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
class LehrauftragRow {

  @Id private UUID id;

  @Column("lehrer_id")
  private UUID lehrkraftId;

  private UUID klasseId;
  private UUID fachId;
  private boolean stillgelegt;
  @Version private long version;
}
