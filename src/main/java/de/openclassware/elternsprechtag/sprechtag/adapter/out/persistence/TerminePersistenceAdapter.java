package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Erfüllt den {@code Termine}-Port über Spring Data JDBC. */
@RequiredArgsConstructor
@Component
class TerminePersistenceAdapter implements Termine {

  private final TerminZeilen zeilen;

  @Override
  public Optional<Termin> load(TerminId id) {
    return zeilen.findById(id.value()).map(TerminMapper::zuAggregat);
  }

  @Override
  public Optional<Termin> loadByBuchung(BuchungId buchung) {
    return zeilen
        .findeTerminIdZuBuchung(buchung.value())
        .flatMap(zeilen::findById)
        .map(TerminMapper::zuAggregat);
  }

  @Override
  public void save(Termin termin) {
    // Wirft OptimisticLockingFailureException, wenn die Version am Root nicht mehr passt — der
    // Konfliktfall, den der Buchungs-Use-Case in TerminBelegtException übersetzt.
    zeilen.save(TerminMapper.zuZeile(termin));
  }

  @Override
  public void saveAll(List<Termin> termine) {
    List<TerminZeile> alle = new ArrayList<>(termine.size());
    for (Termin termin : termine) {
      alle.add(TerminMapper.zuZeile(termin));
    }
    zeilen.saveAll(alle);
  }

  @Override
  public boolean existFor(SprechtagId sprechtag) {
    return zeilen.zaehleFuerSprechtag(sprechtag.value()) > 0;
  }

  @Override
  public boolean wasGebucht(SprechtagId sprechtag) {
    return zeilen.zaehleBuchungenFuerSprechtag(sprechtag.value()) > 0;
  }

  @Override
  public void deleteFor(SprechtagId sprechtag) {
    zeilen.loescheFuerSprechtag(sprechtag.value());
  }
}
