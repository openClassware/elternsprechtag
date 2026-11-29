package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Query port of the Buchung side: handwritten SQL past the aggregates. The rows read exclusively
 * the <em>frozen</em> columns of the Buchung — no join into the Stammdaten, so that an import does
 * not change the Auswertung of a past Sprechtag (ADR 0003).
 */
public interface BuchungQueries {

  /**
   * All Buchungen of a Sprechtag, those that hold as well as stornierte, chronological by start
   * time — the basis of the Auswertung. It includes stornierte so that their Angaben can be
   * entfernt at the request of the Familie (Issue #129); what of it counts is decided by the use
   * case.
   */
  List<AuswertungRow> buchungenForAuswertung(SprechtagId sprechtag);

  /**
   * The Buchungen of exactly these ids, chronological — the set of an operation for the
   * Buchungsbestätigung mail. Unknown ids simply return no row.
   */
  List<ReceiptRow> receipts(List<BuchungId> buchungen);

  /**
   * The receipts of the active Buchungen of this Sprechtag — the basis of an Absage. One row per
   * Buchung, sorted by Empfänger and time of day: the dispatch itself bundles per address and
   * Schüler (ADR 0007) and has to know which Buchungen a message carries (Issue #110).
   */
  List<ReceiptRow> activeReceipts(SprechtagId sprechtag);

  /**
   * How many Empfänger — per address and Schüler (ADR 0007) — {@link #activeReceipts(SprechtagId)}
   * comprises, that is, how many Absagen would go out.
   */
  long countActiveEmpfaenger(SprechtagId sprechtag);

  /**
   * The ids of the active Buchungen of this Sprechtag without an Erinnerung so far — the candidates
   * of a scheduler run (Issue #107). The timestamp stands at the Buchung, not in the read model
   * here: it only returns whom the scheduler has to look at; the binding check and setting happens
   * at the aggregate through {@code Termin.remindBuchung}.
   */
  List<BuchungId> activeBuchungenWithoutErinnerung(SprechtagId sprechtag);

  /**
   * The messages of this Sprechtag that did not reach their Familie (Issue #110) — one row per
   * message, sorted by point in time. A message is one type to one Empfänger (address and Schüler,
   * ADR 0007) at one point in time. A fehlgeschlagene Zustellung only belongs to the list as long
   * as it still concerns someone: at an active Buchung or as an Ausfall message (whose Buchung
   * became entfallen precisely because of it), and never at an anonymisierte one.
   */
  List<NotReachedRow> notReached(SprechtagId sprechtag);

  /**
   * Per Sprechtag, how many messages {@link #notReached(SprechtagId)} comprises — counted per
   * message, not per Buchung. Sprechtage without such a message are missing from the map.
   */
  Map<UUID, Integer> notReachedBySprechtag();

  /**
   * A row of the Termin plan of a Lehrkraft. {@code notiz} and {@code anonymisiertAm} may be {@code
   * null}.
   *
   * <p>The row carries the {@code buchungId} so that the user interface can relate an action to
   * exactly this Buchung — without it a row in the Termin plan would not be addressable.
   *
   * <p>Name and Kürzel of the Lehrkraft are included although they would usually come from the
   * Stammdaten as well: they are the frozen state and the only source if the Lehrauftrag has
   * disappeared in the meantime.
   */
  record AuswertungRow(
      UUID buchungId,
      UUID lehrkraftId,
      String lehrkraftName,
      String lehrkraftKuerzel,
      LocalTime startTime,
      String schuelerName,
      String klasse,
      String fach,
      String elternName,
      String notiz,
      boolean storniert,
      boolean entfallen,
      LocalDateTime anonymisiertAm) {}

  /**
   * A row for the receipt of a Buchung. Carries the Sprechtag id along so that the dispatch fetches
   * the header data through the Sprechtag port instead of through a join, and the Buchung id so
   * that it can report which Buchungen a message carried. {@code notiz} may be {@code null}.
   */
  record ReceiptRow(
      BuchungId buchung,
      UUID sprechtagId,
      LocalTime time,
      String lehrkraftName,
      String fach,
      String notiz,
      String elternName,
      String schuelerName,
      String elternEmail,
      String klasse) {}

  /**
   * A message that did not reach its Familie. {@code elternNames} are the different spellings of
   * all Buchungen it carried — a Nachtragen for the same Schüler can spell the name differently.
   */
  record NotReachedRow(
      MailType type,
      LocalDateTime timestamp,
      String elternEmail,
      String schuelerName,
      String klasse,
      List<String> elternNames) {}
}
