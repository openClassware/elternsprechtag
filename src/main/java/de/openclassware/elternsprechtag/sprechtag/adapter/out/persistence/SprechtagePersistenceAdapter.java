package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Erfüllt den {@code Sprechtage}-Port über Spring Data JDBC. */
@RequiredArgsConstructor
@Component
class SprechtagePersistenceAdapter implements Sprechtage {

  private final SprechtagRows rows;

  @Override
  public Optional<Sprechtag> load(SprechtagId id) {
    return rows.findById(id.value()).map(SprechtagMapper::toAggregate);
  }

  @Override
  public Optional<Sprechtag> loadByAccessToken(AccessToken token) {
    return rows.findByAccessToken(token.value()).map(SprechtagMapper::toAggregate);
  }

  @Override
  public void save(Sprechtag sprechtag) {
    // Wirft OptimisticLockingFailureException, wenn die Version am Root nicht mehr passt — zwei
    // Organizer-Fenster, die denselben Sprechtag gleichzeitig geändert haben.
    rows.save(SprechtagMapper.toRow(sprechtag));
  }

  @Override
  public void delete(Sprechtag sprechtag) {
    // delete(entity) statt deleteById: Nur so prüft Spring Data JDBC die Version mit und wirft
    // OptimisticLockingFailureException, wenn der Sprechtag inzwischen veröffentlicht wurde.
    rows.delete(SprechtagMapper.toRow(sprechtag));
  }
}
