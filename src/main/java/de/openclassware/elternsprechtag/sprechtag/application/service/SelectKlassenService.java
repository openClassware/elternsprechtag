package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen.KlasseData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts together what the edit form may offer for selection.
 *
 * <p>It also exists as an entry of its own because the presenters exclusively call use case ports
 * and the way into a foreign context should lead through one named place. But it does have its own
 * rule: active Klassen <em>plus</em> those already selected. It stands here and not in the view
 * because a wrong answer to it silently takes a Klasse away from an Entwurf.
 */
@RequiredArgsConstructor
@Service
class SelectKlassenService implements SelectKlassen {

  private final Klassen klassen;

  @Override
  @Transactional(readOnly = true)
  public List<KlasseOption> selectableKlassen(Collection<UUID> alreadySelected) {
    List<KlasseData> selectable = klassen.selectable();
    if (alreadySelected.isEmpty()) {
      return selectable.stream().map(SelectKlassenService::toOption).toList();
    }

    // Two queries instead of one: the foreign context answers "active?" and "what is it called?"
    // separately, and nothing joins across the boundary (ADR 0003). A school has dozens of Klassen.
    Set<UUID> active = new HashSet<>();
    for (KlasseData klasse : selectable) {
      active.add(klasse.id());
    }
    List<KlasseOption> options = new ArrayList<>();
    // `all()` already comes sorted by name; the selection from it keeps the order.
    for (KlasseData klasse : klassen.all()) {
      if (active.contains(klasse.id()) || alreadySelected.contains(klasse.id())) {
        options.add(toOption(klasse));
      }
    }
    return options;
  }

  private static KlasseOption toOption(KlasseData klasse) {
    return new KlasseOption(klasse.id(), klasse.name());
  }
}
