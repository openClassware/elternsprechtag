package de.openclassware.elternsprechtag.schulorganisation.application.port.out;

import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import java.util.Optional;

/** Aggregate repository of the Fächer. See {@link Lehrkraefte} for the common guarantees. */
public interface Faecher {

  Optional<Fach> load(FachId id);

  void save(Fach fach);
}
