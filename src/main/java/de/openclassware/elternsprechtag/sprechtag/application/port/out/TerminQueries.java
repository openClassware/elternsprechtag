package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Query port of the Termin side: handwritten SQL that bypasses the aggregates. Building the Slot
 * display of a Sprechtag through aggregates would be roughly 600 load operations (ADR 0003).
 */
public interface TerminQueries {

  /** All Slots of a Sprechtag, chronological. */
  List<SlotRow> slots(SprechtagId sprechtag);

  /**
   * A Slot as the database knows it. {@code buchbar} is derived — offered and without an active
   * Buchung; there is no column for it. The same question that {@code Termin.isBuchbar()} answers
   * at the aggregate, and therefore the same word.
   *
   * <p>Why a flag and not the state: this slice does not distinguish between "vergeben" and
   * "entfällt" on the read side yet — the Eltern view does not know the third state yet
   * (`ABDECKUNG.md` line 230). It is stored, it becomes visible with the Ausfall route.
   */
  record SlotRow(UUID terminId, UUID lehrkraftId, LocalTime time, boolean buchbar) {}

  /**
   * All Slots of this Lehrkraft at this Sprechtag, chronological — the offer of the Ausfall dialog
   * (bulk action "Lehrkraft fällt aus", Issue #156). Unlike {@link #slots}, this slice
   * distinguishes the three states of a Slot and, with an active Buchung, carries along its receipt
   * data.
   */
  List<AusfallRow> ausfallSlots(SprechtagId sprechtag, LehrkraftId lehrkraft);

  /** State of a Slot from the point of view of the Ausfall bulk action. */
  enum AusfallSlotState {
    BUCHBAR,
    VERGEBEN,
    ENTFALLEN
  }

  /**
   * A Slot in the Ausfall dialog. {@code schuelerName}, {@code elternName} and {@code
   * empfaengerKey} are only set at {@link AusfallSlotState#VERGEBEN}, otherwise {@code null}. The
   * Empfänger key stands for address and Schüler (ADR 0007) — it is not displayed in the dialog,
   * but only serves the local counting of affected Schüler.
   */
  record AusfallRow(
      UUID terminId,
      LocalTime time,
      AusfallSlotState state,
      String schuelerName,
      String elternName,
      String empfaengerKey) {}

  /**
   * Number of entfallene Termine per Lehrkraft at this Sprechtag — the third source of the
   * Auswertung (Issue #160), beside the Lehrkräfte from the Schulorganisation and the Buchung rows
   * from {@link BuchungQueries}. Only Lehrkräfte with at least one entfallener Termin are included.
   */
  List<EntfallenRow> entfalleneByLehrkraft(SprechtagId sprechtag);

  /**
   * {@code count} is always greater than zero — whoever has no entfallener Termin is missing from
   * the list.
   */
  record EntfallenRow(UUID lehrkraftId, int count) {}

  /**
   * All offered Slots of a Sprechtag together with the Buchung that holds, chronological — the
   * material of the printed Tagespläne (Issue #120). Entfallene Slots are missing, stornierte
   * Buchungen as well: the sheet shows who is coming and where there is still room.
   */
  List<TagesplanRow> tagesplan(SprechtagId sprechtag);

  /**
   * A Slot of the Tagesplan. Without a Buchung that holds, {@code vergeben} is false and all
   * Angaben of the Buchung are {@code null}. Name and Kürzel of the Lehrkraft are the frozen state
   * of the Buchung — the only source if their Lehrauftrag has disappeared in the meantime. {@code
   * notiz} and {@code anonymisiertAm} may be {@code null} even with a Buchung.
   */
  record TagesplanRow(
      UUID lehrkraftId,
      LocalTime startTime,
      boolean vergeben,
      String lehrkraftName,
      String lehrkraftKuerzel,
      String schuelerName,
      String klasse,
      String fach,
      String elternName,
      String notiz,
      LocalDateTime anonymisiertAm) {}

  /**
   * The Termine of a Sprechtag on which at least one Buchung hangs — active or storniert. The
   * candidates of the Anonymisierung run (Issue #126); the replacing happens at the {@code Termin}
   * aggregate.
   */
  List<TerminId> withBuchungen(SprechtagId sprechtag);

  /**
   * The Lehrkräfte that already have at least one Termin at this Sprechtag — whoever is missing
   * here has no Slots yet (Termine ergänzen).
   */
  Set<LehrkraftId> lehrkraefteWithTermine(SprechtagId sprechtag);
}
