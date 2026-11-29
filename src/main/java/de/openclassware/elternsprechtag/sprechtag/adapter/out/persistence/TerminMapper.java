package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchungsziel;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Notiz;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import de.openclassware.elternsprechtag.sprechtag.domain.TimeRange;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Übersetzt in beide Richtungen zwischen Aggregat und Persistenzmodell. Die einzige Stelle, an der
 * beide Formen einander sehen — daran hängt, dass die Domäne nichts von Spring Data weiß.
 */
final class TerminMapper {

  private TerminMapper() {}

  static Termin toAggregate(TerminRow row) {
    // Chronologisch, damit „die erste Buchung" im Aggregat dasselbe heißt wie auf der Leseseite;
    // die Set-Spalte gibt keine Reihenfolge her.
    List<Buchung> buchungen =
        row.getBuchungen().stream()
            .sorted(Comparator.comparing(BuchungRow::getCreatedAt))
            .map(TerminMapper::toBuchung)
            .toList();
    return Termin.reconstitute(
        TerminId.of(row.getId()),
        SprechtagId.of(row.getSprechtagId()),
        LehrkraftId.of(row.getLehrkraftId()),
        new TimeRange(row.getStartTime(), row.getEndTime()),
        row.getAvailability(),
        row.getVersion(),
        buchungen);
  }

  private static Buchung toBuchung(BuchungRow row) {
    return Buchung.reconstitute(
        BuchungId.of(row.getId()),
        row.getCreatedAt(),
        new Familie(row.getElternName(), row.getSchuelerName(), row.getElternEmail()),
        new Buchungsziel(
            LehrauftragId.of(row.getLehrauftragId()),
            LehrkraftId.of(row.getLehrkraftId()),
            row.getLehrkraftName(),
            row.getLehrkraftKuerzel(),
            row.getKlasseName(),
            row.getFachName()),
        Notiz.ofNullable(row.getNotiz()).orElse(null),
        row.getStatus(),
        row.getErinnerungSentAt(),
        row.getAnonymisiertAm());
  }

  static TerminRow toRow(Termin termin) {
    Set<BuchungRow> buchungen = new LinkedHashSet<>();
    for (Buchung buchung : termin.buchungen()) {
      buchungen.add(toRow(buchung));
    }
    return new TerminRow(
        termin.id().value(),
        termin.timeRange().start(),
        termin.timeRange().end(),
        termin.availability(),
        termin.version(),
        termin.lehrkraft().value(),
        termin.sprechtag().value(),
        buchungen);
  }

  private static BuchungRow toRow(Buchung buchung) {
    Buchungsziel buchungsziel = buchung.buchungsziel();
    return new BuchungRow(
        buchung.id().value(),
        buchung.createdAt(),
        buchung.status(),
        buchung.familie().schuelerName(),
        buchung.familie().elternName(),
        buchung.familie().email(),
        buchung.notiz().map(Notiz::text).orElse(null),
        buchungsziel.origin().value(),
        buchungsziel.lehrkraft().value(),
        buchungsziel.lehrkraftName(),
        buchungsziel.lehrkraftKuerzel(),
        buchungsziel.klasse(),
        buchungsziel.fach(),
        buchung.erinnerungSentAt().orElse(null),
        buchung.anonymisiertAm().orElse(null));
  }
}
