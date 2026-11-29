package de.openclassware.elternsprechtag.schulorganisation.application.service;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries.KlasseData;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries.LehrauftragData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers the questions the Sprechtag context asks the Schulorganisation — and nothing else.
 *
 * <p>It decides little and passes much through, and that is the right amount here: the queries are
 * pure read queries, their rules (which records count as active, in which order) stand in the SQL
 * of the query adapter. What this use case provides is the <em>boundary</em> — it translates the
 * read models of this context into the records of its inbound port, so that nothing from the inside
 * shows through to the outside. If it were dropped, the foreign context would hang on a port that
 * expressly belongs to the persistence.
 */
@RequiredArgsConstructor
@Service
class StammdatenService implements Stammdaten {

  private final StammdatenQueries queries;

  @Override
  @Transactional(readOnly = true)
  public List<LehrauftragSnapshot> lehrauftraegeByKlasse(UUID klasseId) {
    return queries.lehrauftraegeByKlasse(klasseId).stream()
        .map(StammdatenService::toSnapshot)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<LehrauftragSnapshot> lehrauftrag(UUID lehrauftragId) {
    return queries.lehrauftrag(lehrauftragId).map(StammdatenService::toSnapshot);
  }

  @Override
  @Transactional(readOnly = true)
  public List<KlasseOption> selectableKlassen() {
    return toOptions(queries.activeKlassen());
  }

  @Override
  @Transactional(readOnly = true)
  public List<KlasseOption> allKlassen() {
    return toOptions(queries.allKlassen());
  }

  private static List<KlasseOption> toOptions(List<KlasseData> klassen) {
    return klassen.stream().map(klasse -> new KlasseOption(klasse.id(), klasse.name())).toList();
  }

  private static LehrauftragSnapshot toSnapshot(LehrauftragData data) {
    return new LehrauftragSnapshot(
        data.id(),
        data.lehrkraftId(),
        data.kuerzel(),
        data.firstName(),
        data.lastName(),
        data.klasse(),
        data.fach());
  }
}
