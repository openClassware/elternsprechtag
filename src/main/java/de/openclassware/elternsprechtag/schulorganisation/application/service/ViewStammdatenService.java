package de.openclassware.elternsprechtag.schulorganisation.application.service;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers the maintenance lists from the read path; nothing is loaded as an aggregate. */
@RequiredArgsConstructor
@Service
class ViewStammdatenService implements ViewStammdaten {

  private final StammdatenQueries queries;

  @Override
  @Transactional(readOnly = true)
  public List<KlasseItem> klassen(String search, boolean includeStillgelegt) {
    return queries.searchKlassen(search, includeStillgelegt).stream()
        .map(klasse -> new KlasseItem(klasse.id(), klasse.name(), klasse.stillgelegt()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<LehrkraftItem> lehrkraefte(String search, boolean includeStillgelegt) {
    return queries.searchLehrkraefte(search, includeStillgelegt).stream()
        .map(ViewStammdatenService::toItem)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<LehrkraftItem> lehrkraft(UUID id) {
    return queries.lehrkraft(id).map(ViewStammdatenService::toItem);
  }

  @Override
  @Transactional(readOnly = true)
  public List<LehrauftragItem> lehrauftraege(UUID lehrkraftId) {
    return queries.lehrauftraegeOfLehrkraft(lehrkraftId).stream()
        .map(
            data ->
                new LehrauftragItem(
                    data.id(),
                    data.fachId(),
                    data.fach(),
                    data.fachStillgelegt(),
                    data.klasseId(),
                    data.klasse(),
                    data.klasseStillgelegt()))
        .toList();
  }

  private static LehrkraftItem toItem(StammdatenQueries.LehrkraftListData data) {
    return new LehrkraftItem(
        data.id(), data.firstName(), data.lastName(), data.kuerzel(), data.stillgelegt());
  }

  @Override
  @Transactional(readOnly = true)
  public List<FachItem> faecher(String search, boolean includeStillgelegt) {
    return queries.searchFaecher(search, includeStillgelegt).stream()
        .map(
            fach ->
                new FachItem(fach.id(), fach.name(), fach.kuerzel(), fach.stillgelegt()))
        .toList();
  }
}
