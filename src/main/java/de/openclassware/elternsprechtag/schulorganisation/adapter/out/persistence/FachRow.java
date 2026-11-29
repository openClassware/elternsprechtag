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
 * Persistence model of the Fach. See {@link LehrkraftRow} for the common conventions.
 *
 * <p>The column is called {@code short_name}, the field {@code kuerzel} as in the domain — the
 * {@code @Column} carries the difference.
 */
@Table("faecher")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
class FachRow {

  @Id private UUID id;
  private String name;

  @Column("short_name")
  private String kuerzel;

  private boolean stillgelegt;
  @Version private long version;
}
