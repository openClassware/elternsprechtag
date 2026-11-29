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
 * Translates in both directions between the Stammdaten aggregates and their persistence models. The
 * only place where both forms see each other — that is what the domain knowing nothing about Spring
 * Data hangs on.
 *
 * <p>All four aggregates in one mapper, because each translation is three lines long and four files
 * would only carry the same import block four times.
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
