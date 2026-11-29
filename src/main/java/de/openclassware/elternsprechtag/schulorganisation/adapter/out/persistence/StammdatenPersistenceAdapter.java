package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Faecher;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Klassen;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrkraefte;
import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Erfüllt die vier Aggregat-Repositories dieses Kontexts über Spring Data JDBC.
 *
 * <p><b>Ein Adapter für vier Ports</b>, entgegen der sonstigen Eins-zu-eins-Zuordnung: Die vier
 * Stammdaten-Aggregate liegen je in genau einer Tabelle ohne Kindzeilen, und ihre Übersetzung ist
 * viermal dieselbe Bewegung — laden, mappen, speichern. Vier Klassen dafür wären vier Dateien mit
 * identischer Struktur und ohne eigene Entscheidung. Die Ports bleiben getrennt, und genau darauf
 * kommt es an: Jeder Use Case bekommt weiterhin nur das Repository, das er braucht, und wenn ein
 * Aggregat später eine eigene Persistenzfrage aufwirft, zieht es hier allein aus.
 */
@RequiredArgsConstructor
@Component
class StammdatenPersistenceAdapter implements Lehrkraefte, Klassen, Faecher, Lehrauftraege {

  private final LehrkraftRows lehrkraefte;
  private final KlasseRows klassen;
  private final FachRows faecher;
  private final LehrauftragRows lehrauftraege;

  @Override
  public Optional<Lehrkraft> load(LehrkraftId id) {
    return lehrkraefte.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Lehrkraft lehrkraft) {
    lehrkraefte.save(StammdatenMapper.toRow(lehrkraft));
  }

  @Override
  public Optional<Klasse> load(KlasseId id) {
    return klassen.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Klasse klasse) {
    klassen.save(StammdatenMapper.toRow(klasse));
  }

  @Override
  public Optional<Fach> load(FachId id) {
    return faecher.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Fach fach) {
    faecher.save(StammdatenMapper.toRow(fach));
  }

  @Override
  public Optional<Lehrauftrag> load(LehrauftragId id) {
    return lehrauftraege.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Lehrauftrag lehrauftrag) {
    lehrauftraege.save(StammdatenMapper.toRow(lehrauftrag));
  }
}
