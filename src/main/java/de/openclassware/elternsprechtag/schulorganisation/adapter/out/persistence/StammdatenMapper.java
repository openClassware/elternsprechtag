package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;

/**
 * Übersetzt in beide Richtungen zwischen den Stammdaten-Aggregaten und ihren Persistenzmodellen.
 * Die einzige Stelle, an der beide Formen einander sehen — daran hängt, dass die Domäne nichts von
 * Spring Data weiß.
 *
 * <p>Alle vier Aggregate in einem Mapper, weil jede Übersetzung drei Zeilen lang ist und vier
 * Dateien nur denselben Import-Block viermal trügen.
 */
final class StammdatenMapper {

  private StammdatenMapper() {}

  static Lehrkraft toAggregate(LehrkraftRow row) {
    return Lehrkraft.reconstitute(
        LehrkraftId.of(row.getId()),
        row.getVersion(),
        row.getFirstName(),
        row.getLastName(),
        row.getKuerzel(),
        row.isStillgelegt());
  }

  static LehrkraftRow toRow(Lehrkraft lehrkraft) {
    return new LehrkraftRow(
        lehrkraft.id().value(),
        lehrkraft.firstName(),
        lehrkraft.lastName(),
        lehrkraft.kuerzel(),
        lehrkraft.isStillgelegt(),
        lehrkraft.version());
  }

  static Klasse toAggregate(KlasseRow row) {
    return Klasse.reconstitute(
        KlasseId.of(row.getId()),
        row.getVersion(),
        row.getName(),
        row.isStillgelegt());
  }

  static KlasseRow toRow(Klasse klasse) {
    return new KlasseRow(
        klasse.id().value(), klasse.name(), klasse.isStillgelegt(), klasse.version());
  }

  static Fach toAggregate(FachRow row) {
    return Fach.reconstitute(
        FachId.of(row.getId()),
        row.getVersion(),
        row.getName(),
        row.getKuerzel(),
        row.isStillgelegt());
  }

  static FachRow toRow(Fach fach) {
    return new FachRow(
        fach.id().value(), fach.name(), fach.kuerzel(), fach.isStillgelegt(), fach.version());
  }

  static Lehrauftrag toAggregate(LehrauftragRow row) {
    return Lehrauftrag.reconstitute(
        LehrauftragId.of(row.getId()),
        row.getVersion(),
        LehrkraftId.of(row.getLehrkraftId()),
        KlasseId.of(row.getKlasseId()),
        FachId.of(row.getFachId()),
        row.isStillgelegt());
  }

  static LehrauftragRow toRow(Lehrauftrag lehrauftrag) {
    return new LehrauftragRow(
        lehrauftrag.id().value(),
        lehrauftrag.lehrkraft().value(),
        lehrauftrag.klasse().value(),
        lehrauftrag.fach().value(),
        lehrauftrag.isStillgelegt(),
        lehrauftrag.version());
  }
}
