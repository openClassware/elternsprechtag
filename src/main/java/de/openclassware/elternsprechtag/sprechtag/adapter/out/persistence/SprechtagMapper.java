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

  static Sprechtag zuAggregat(SprechtagZeile zeile) {
    List<KlasseId> klassen =
        zeile.getKlassen().stream().map(k -> KlasseId.of(k.klasseId())).toList();
    return Sprechtag.reconstitute(
        SprechtagId.of(zeile.getId()),
        zeile.getVersion(),
        zeile.getTitel(),
        zeile.getLocation(),
        zeile.getDescription(),
        Schulkontakt.of(zeile.getSchulkontakt()),
        AccessToken.of(zeile.getAccessToken()),
        zeile.getStartDate(),
        new Zeitfenster(zeile.getStartTime(), zeile.getEndTime()),
        Slotdauer.ofMinutes(zeile.getSlotInMinutes()),
        klassen,
        zeile.getStatus(),
        zeile.getErinnerungVorlauf(),
        Anmeldefrist.ofDays(zeile.getAnmeldefristTage()),
        zeile.getAnonymisiertAm());
  }

  static SprechtagZeile zuZeile(Sprechtag sprechtag) {
    Set<SprechtagKlasseZeile> klassen = new LinkedHashSet<>();
    for (KlasseId klasse : sprechtag.klassen()) {
      klassen.add(new SprechtagKlasseZeile(klasse.value()));
    }
    return new SprechtagZeile(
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
