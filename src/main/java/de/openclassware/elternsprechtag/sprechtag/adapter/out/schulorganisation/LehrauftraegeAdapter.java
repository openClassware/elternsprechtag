package de.openclassware.elternsprechtag.sprechtag.adapter.out.schulorganisation;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten.LehrauftragSnapshot;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The boundary to the Schulorganisation, seen from this side: it fulfills the {@code Lehrauftraege}
 * port of this context by calling the {@code port/in} of the other.
 *
 * <p>That this adapter lies in a package of its own next to {@code out/persistence} says exactly
 * what matters: there is no SQL here. The access goes through a foreign use case that decides
 * itself what it hands out — if its persistence changes, this context does not notice anything.
 *
 * <p>Translation happens in both directions: bare {@link UUID}s outward (the other context has its
 * own typed ids and should not know ours), typed ids of this context inward.
 */
@RequiredArgsConstructor
@Component
class LehrauftraegeAdapter implements Lehrauftraege {

  private final Stammdaten stammdaten;

  @Override
  public Optional<LehrauftragData> load(LehrauftragId id) {
    return stammdaten.lehrauftrag(id.value()).map(LehrauftraegeAdapter::toData);
  }

  @Override
  public List<LehrauftragData> forKlasse(UUID klasseId) {
    return stammdaten.lehrauftraegeByKlasse(klasseId).stream()
        .map(LehrauftraegeAdapter::toData)
        .toList();
  }

  private static LehrauftragData toData(LehrauftragSnapshot snapshot) {
    return new LehrauftragData(
        LehrauftragId.of(snapshot.id()),
        LehrkraftId.of(snapshot.lehrkraftId()),
        snapshot.kuerzel(),
        snapshot.firstName(),
        snapshot.lastName(),
        snapshot.klasse(),
        snapshot.fach());
  }
}
