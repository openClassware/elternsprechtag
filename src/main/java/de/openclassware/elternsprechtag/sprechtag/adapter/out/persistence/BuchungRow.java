package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Persistence model of a Buchung — child row of the {@link TerminRow} aggregate. Spring Data
 * annotations lie exclusively here, never at the aggregate (ADR 0004).
 *
 * <p>{@code termin_id} is deliberately <b>no</b> field: the column is the back reference of the
 * {@code @MappedCollection} at the root and is set by Spring Data. A second field on it would be a
 * second truth.
 *
 * <p>{@code lehrkraftId}, {@code lehrkraftName}, {@code lehrkraftKuerzel}, {@code klasseName} and
 * {@code fachName} are the state <em>frozen</em> at the time of the Buchen; {@code lehrauftragId}
 * only stays as a trace of origin (ADR 0003).
 */
@Table("buchungen")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
class BuchungRow {

  @Id private UUID id;
  @Column("erstellt_am")
  private LocalDateTime createdAt;
  private BuchungStatus status;
  private String schuelerName;
  private String elternName;
  private String elternEmail;
  private String notiz;
  private UUID lehrauftragId;
  private UUID lehrkraftId;
  private String lehrkraftName;
  private String lehrkraftKuerzel;
  private String klasseName;
  private String fachName;

  /** {@code null} means: no Erinnerung sent yet (Issue #107). */
  @Column("erinnerung_versendet_am")
  private LocalDateTime erinnerungSentAt;

  /** {@code null} means: the Buchung still carries the Angaben of the Familie (Issue #129). */
  private LocalDateTime anonymisiertAm;
}
