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

  static Termin zuAggregat(TerminZeile zeile) {
    // Chronologisch, damit „die erste Buchung" im Aggregat dasselbe heißt wie auf der Leseseite;
    // die Set-Spalte gibt keine Reihenfolge her.
    List<Buchung> buchungen =
        zeile.getBuchungen().stream()
            .sorted(Comparator.comparing(BuchungZeile::getErstelltAm))
            .map(TerminMapper::zuBuchung)
            .toList();
    return Termin.reconstitute(
        TerminId.of(zeile.getId()),
        SprechtagId.of(zeile.getSprechtagId()),
        LehrkraftId.of(zeile.getLehrerId()),
        new TimeRange(zeile.getStartzeit(), zeile.getEndzeit()),
        zeile.getVerfuegbarkeit(),
        zeile.getVersion(),
        buchungen);
  }

  private static Buchung zuBuchung(BuchungZeile zeile) {
    return Buchung.reconstitute(
        BuchungId.of(zeile.getId()),
        zeile.getErstelltAm(),
        new Familie(zeile.getElternName(), zeile.getSchuelerName(), zeile.getElternEmail()),
        new Buchungsziel(
            LehrauftragId.of(zeile.getLehrauftragId()),
            LehrkraftId.of(zeile.getLehrkraftId()),
            zeile.getLehrkraftName(),
            zeile.getLehrkraftKuerzel(),
            zeile.getKlasseName(),
            zeile.getFachName()),
        Notiz.ofNullable(zeile.getNotiz()).orElse(null),
        zeile.getStatus(),
        zeile.getErinnerungVersendetAm(),
        zeile.getAnonymisiertAm());
  }

  static TerminZeile zuZeile(Termin termin) {
    Set<BuchungZeile> buchungen = new LinkedHashSet<>();
    for (Buchung buchung : termin.buchungen()) {
      buchungen.add(zuZeile(buchung));
    }
    return new TerminZeile(
        termin.id().value(),
        termin.timeRange().start(),
        termin.timeRange().end(),
        termin.availability(),
        termin.version(),
        termin.lehrkraft().value(),
        termin.sprechtag().value(),
        buchungen);
  }

  private static BuchungZeile zuZeile(Buchung buchung) {
    Buchungsziel ziel = buchung.buchungsziel();
    return new BuchungZeile(
        buchung.id().value(),
        buchung.createdAt(),
        buchung.status(),
        buchung.familie().schuelerName(),
        buchung.familie().elternName(),
        buchung.familie().email(),
        buchung.notiz().map(Notiz::text).orElse(null),
        ziel.origin().value(),
        ziel.lehrkraft().value(),
        ziel.lehrkraftName(),
        ziel.lehrkraftKuerzel(),
        ziel.klasse(),
        ziel.fach(),
        buchung.erinnerungSentAt().orElse(null),
        buchung.anonymisiertAm().orElse(null));
  }
}
