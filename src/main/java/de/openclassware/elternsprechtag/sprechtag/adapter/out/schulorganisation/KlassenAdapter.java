package de.openclassware.elternsprechtag.sprechtag.adapter.out.schulorganisation;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The second way across the context boundary, next to {@link LehrauftraegeAdapter}: the Klassen of
 * the Schulorganisation, read through its {@code port/in}.
 */
@RequiredArgsConstructor
@Component
class KlassenAdapter implements Klassen {

  private final Stammdaten stammdaten;

  @Override
  public List<KlasseData> selectable() {
    return toData(stammdaten.selectableKlassen());
  }

  @Override
  public List<KlasseData> all() {
    return toData(stammdaten.allKlassen());
  }

  private static List<KlasseData> toData(List<KlasseOption> options) {
    return options.stream().map(option -> new KlasseData(option.id(), option.name())).toList();
  }
}
