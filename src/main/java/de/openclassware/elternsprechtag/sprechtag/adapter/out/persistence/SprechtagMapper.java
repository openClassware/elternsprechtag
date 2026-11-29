package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.Schulkontakt;
import de.openclassware.elternsprechtag.sprechtag.domain.Slotdauer;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Zeitfenster;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Übersetzt in beide Richtungen zwischen Sprechtag-Aggregat und Persistenzmodell. Die einzige
 * Stelle, an der beide Formen einander sehen — daran hängt, dass die Domäne nichts von Spring Data
 * weiß.
 */
final class SprechtagMapper {

  private SprechtagMapper() {}

  static Sprechtag toAggregate(SprechtagRow row) {
    List<KlasseId> klassen =
        row.getKlassen().stream().map(k -> KlasseId.of(k.klasseId())).toList();
    return Sprechtag.reconstitute(
        SprechtagId.of(row.getId()),
        row.getVersion(),
        row.getTitle(),
        row.getLocation(),
        row.getDescription(),
        Schulkontakt.of(row.getSchulkontakt()),
        AccessToken.of(row.getAccessToken()),
        row.getStartDate(),
        new Zeitfenster(row.getStartTime(), row.getEndTime()),
        Slotdauer.ofMinutes(row.getSlotInMinutes()),
        klassen,
        row.getStatus(),
        row.getErinnerungLeadTime(),
        Anmeldefrist.ofDays(row.getAnmeldefristDays()),
        row.getAnonymisiertAm());
  }

  static SprechtagRow toRow(Sprechtag sprechtag) {
    Set<SprechtagKlasseRow> klassen = new LinkedHashSet<>();
    for (KlasseId klasse : sprechtag.klassen()) {
      klassen.add(new SprechtagKlasseRow(klasse.value()));
    }
    return new SprechtagRow(
        sprechtag.id().value(),
        sprechtag.title(),
        sprechtag.location(),
        sprechtag.description(),
        sprechtag.schulkontakt().text(),
        sprechtag.date(),
        sprechtag.zeitfenster().start(),
        sprechtag.zeitfenster().end(),
        sprechtag.slotdauer().minutes(),
        sprechtag.accessToken().value(),
        sprechtag.status(),
        sprechtag.erinnerungLeadTime(),
        sprechtag.anmeldefrist().daysBefore(),
        sprechtag.anonymisiertAm().orElse(null),
        sprechtag.version(),
        klassen);
  }
}
