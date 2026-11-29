package de.openclassware.elternsprechtag.schulorganisation.application.port.out;

import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import java.util.Optional;

/** Aggregate repository of the Klassen. See {@link Lehrkraefte} for the common guarantees. */
public interface Klassen {

  Optional<Klasse> load(KlasseId id);

  void save(Klasse klasse);
}
