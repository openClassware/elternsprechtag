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
 * Beantwortet die Fragen, die der Sprechtag-Kontext an die Schulorganisation stellt — und sonst
 * nichts.
 *
 * <p>Er entscheidet wenig und reicht viel durch, und das ist hier die richtige Menge: Die Abfragen
 * sind reine Leseabfragen, ihre Regeln (welche Datensätze zählen als aktiv, in welcher Reihenfolge)
 * stehen im SQL des Query-Adapters. Was dieser Use Case leistet, ist die <em>Grenze</em> — er
 * übersetzt die Read-Modelle dieses Kontexts in die Records seines Eingangs-Ports, damit von innen
 * nichts nach außen durchschlägt. Fiele er weg, hinge der fremde Kontext an einem Port, der
 * ausdrücklich der Persistenz gehört.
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
