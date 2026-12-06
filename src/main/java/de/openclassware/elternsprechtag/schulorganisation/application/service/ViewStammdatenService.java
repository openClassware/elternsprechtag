package de.openclassware.elternsprechtag.schulorganisation.application.service;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries;
import java.util.List;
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
}
