package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Query-Port der Terminseite: handgeschriebenes SQL, das die Aggregate umgeht. Die Slot-Anzeige
 * eines Sprechtags über Aggregate zu bauen wären rund 600 Ladevorgänge (ADR 0003).
 */
public interface TerminQueries {

  /** Alle Slots eines Sprechtags, chronologisch. */
  List<SlotRow> slots(SprechtagId sprechtag);

  /**
   * Ein Slot, wie die Datenbank ihn kennt. {@code buchbar} ist abgeleitet — angeboten und ohne
   * aktive Buchung; es gibt keine Spalte dafür. Dieselbe Frage, die
   * {@code Termin.isBuchbar()} am Aggregat beantwortet, und deshalb dasselbe Wort.
   *
   * <p>Warum ein Flag und nicht der Zustand: Diese Scheibe unterscheidet auf der Leseseite noch
   * nicht zwischen „vergeben" und „entfällt" — die Eltern-Ansicht kennt den dritten Zustand noch
   * nicht (`ABDECKUNG.md` Z. 230). Gespeichert ist er, sichtbar wird er mit der Ausfall-Strecke.
   */
  record SlotRow(UUID terminId, UUID lehrkraftId, LocalTime time, boolean buchbar) {}

  /**
   * Alle Slots dieser Lehrkraft an diesem Sprechtag, chronologisch — das Angebot des
   * Ausfall-Dialogs (Sammelaktion „Lehrkraft fällt aus", Issue #156). Anders als {@link #slots}
   * unterscheidet diese Scheibe die drei Zustände eines Slots und trägt bei einer aktiven Buchung
   * deren Beleg-Daten mit.
   */
  List<AusfallRow> ausfallSlots(SprechtagId sprechtag, LehrkraftId lehrkraft);

  /** Zustand eines Slots aus Sicht der Ausfall-Sammelaktion. */
  enum AusfallSlotState {
    BUCHBAR,
    VERGEBEN,
    ENTFALLEN
  }

  /**
   * Ein Slot im Ausfall-Dialog. {@code schuelerName}, {@code elternName} und
   * {@code empfaengerSchluessel} sind nur bei {@link AusfallSlotState#VERGEBEN} gesetzt, sonst
   * {@code null}. Der Empfänger-Schlüssel steht für Adresse und Kind (ADR 0007) — er wird im Dialog
   * nicht angezeigt, sondern dient nur der lokalen Zählung betroffener Kinder.
   */
  record AusfallRow(
      UUID terminId,
      LocalTime time,
      AusfallSlotState state,
      String schuelerName,
      String elternName,
      String empfaengerKey) {}

  /**
   * Anzahl entfallener Termine je Lehrkraft an diesem Sprechtag — die dritte Quelle der
   * Auswertung (Issue #160), neben den Lehrkräften aus der Schulorganisation und den
   * Buchungszeilen aus {@link BuchungQueries}. Nur Lehrkräfte mit mindestens einem entfallenen
   * Termin sind enthalten.
   */
  List<EntfallenRow> entfalleneByLehrkraft(SprechtagId sprechtag);

  /** {@code anzahl} ist stets größer null — wer keinen entfallenen Termin hat, fehlt in der Liste. */
  record EntfallenRow(UUID lehrkraftId, int count) {}

  /**
   * Alle angebotenen Slots eines Sprechtags samt geltender Buchung, chronologisch — der Stoff der
   * gedruckten Tagespläne (Issue #120). Entfallene Slots fehlen, stornierte Buchungen ebenso: Das
   * Blatt zeigt, wer kommt, und wo noch Platz ist.
   */
  List<TagesplanRow> tagesplan(SprechtagId sprechtag);

  /**
   * Ein Slot des Tagesplans. Ohne geltende Buchung ist {@code gebucht} falsch und alle
   * Buchungsangaben sind {@code null}. Name und Kürzel der Lehrkraft sind der eingefrorene Stand
   * der Buchung — die einzige Quelle, wenn ihr Lehrauftrag inzwischen verschwunden ist.
   * {@code notiz} und {@code anonymisiertAm} dürfen auch bei einer Buchung {@code null} sein.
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
   * Die Termine eines Sprechtags, an denen mindestens eine Buchung hängt — aktiv oder storniert. Die
   * Kandidaten des Anonymisierungs-Laufs (Issue #126); ersetzt wird am {@code Termin}-Aggregat.
   */
  List<TerminId> withBuchungen(SprechtagId sprechtag);
}
