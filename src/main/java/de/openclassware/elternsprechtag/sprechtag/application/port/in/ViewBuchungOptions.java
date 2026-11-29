package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use case: what the Eltern view offers for selection — per Lehrkraft of the selected Klasse their
 * Slots.
 *
 * <p>This is a read model and may be outdated: a Slot shown here as buchbar can be vergeben at the
 * submit. The decision is made anew at the aggregate (ADR 0003).
 */
public interface ViewBuchungOptions {

  List<LehrkraftOption> loadLehrkraftOptions(UUID sprechtagId, UUID klasseId);

  /**
   * A Slot in the Eltern view. {@code buchbar} means "is selectable": offered and without an active
   * Buchung. The same question and the same word as {@code Termin.isBuchbar()} — and the same
   * answer, only possibly an older one.
   *
   * <p>Why the two reasons for not being buchbar are not distinguished here: the Eltern view
   * deliberately combines "vergeben" and "entfällt" — the Buchung is prevented twice over anyway
   * (`ABDECKUNG.md`, Phase 4).
   */
  record SlotOption(UUID terminId, LocalTime time, boolean buchbar) {}

  /**
   * A selectable Lehrkraft of the selected Klasse together with their Slots. {@code lehrauftragId}
   * is the Lehrauftrag resolved for (Klasse, Lehrkraft) (Buchungsziel); {@code faecher} lists the
   * Fächer of the Lehrkraft at this Sprechtag (for information only).
   */
  record LehrkraftOption(
      UUID lehrauftragId,
      UUID lehrkraftId,
      String kuerzel,
      String lehrkraftName,
      List<String> faecher,
      List<SlotOption> slots) {}
}
