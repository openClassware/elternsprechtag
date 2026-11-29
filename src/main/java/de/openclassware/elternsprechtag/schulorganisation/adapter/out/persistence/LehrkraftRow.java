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
 * Persistence model of the Lehrkraft.
 *
 * <p>The table is called {@code lehrer} and stays that way: it dates from before the restructuring,
 * and renaming it would bring a migration over a table with foreign keys without anyone outside
 * this class getting anything out of it. To the outside it is called <b>Lehrkraft</b> everywhere
 * (see {@code docs/contexts/schulorganisation/GLOSSARY.md}).
 *
 * <p>The id is assigned by the domain, not by the database; Spring Data recognizes a new row by
 * {@code version == 0} (ADR 0004).
 */
@Table("lehrer")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
class LehrkraftRow {

  @Id private UUID id;

  @Column("vorname")
  private String firstName;

  @Column("nachname")
  private String lastName;

  private String kuerzel;
  private boolean stillgelegt;
  @Version private long version;
}
