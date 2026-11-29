package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Zustellungen;
import de.openclassware.elternsprechtag.sprechtag.domain.Zustellung;
import java.sql.Timestamp;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Component;

/**
 * Fulfills the {@code Zustellungen} port with handwritten SQL instead of Spring Data JDBC: the key
 * is composite (Buchung, type), and writing is always an upsert — a new message of the same type
 * replaces the previous one without anybody having to load it first. Version and detection of new
 * rows, which Spring Data would take care of here, are not needed by this aggregate.
 */
@RequiredArgsConstructor
@Component
class ZustellungenJdbcAdapter implements Zustellungen {

  private static final String UPSERT =
      """
      insert into zustellungen (buchung_id, art, ergebnis, zeitpunkt)
      values (:buchungId, :art, :ergebnis, :zeitpunkt)
      on conflict (buchung_id, art)
      do update set ergebnis = excluded.ergebnis, zeitpunkt = excluded.zeitpunkt
      """;

  private final NamedParameterJdbcTemplate jdbc;

  @Override
  public void save(List<Zustellung> zustellungen) {
    if (zustellungen.isEmpty()) {
      return;
    }
    SqlParameterSource[] rows =
        zustellungen.stream()
            .map(
                zustellung ->
                    new MapSqlParameterSource()
                        .addValue("buchungId", zustellung.buchung().value())
                        .addValue("art", zustellung.type().name())
                        .addValue("ergebnis", zustellung.result().name())
                        .addValue("zeitpunkt", Timestamp.valueOf(zustellung.timestamp())))
            .toArray(SqlParameterSource[]::new);
    jdbc.batchUpdate(UPSERT, rows);
  }
}
