package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads Sprechtage past the aggregates — handwritten SQL for overview and header data.
 *
 * <p>In both cases the Klassen come as a plain list of ids from the link table: their name belongs
 * to the Schulorganisation, and no statement joins across the context boundary (ADR 0003). Putting
 * together happens in the use cases.
 */
@RequiredArgsConstructor
@Component
class SprechtagQueriesJdbcAdapter implements SprechtagQueries {

  private static final String ROWS =
      """
      select id, titel, start_date, start_time, end_time, location, status, access_token,
             anonymisiert_am
        from sprechtage
       order by start_date
      """;

  private static final String HEADER =
      """
      select id, titel, start_date, location, schulkontakt, status, access_token, anonymisiert_am
        from sprechtage
       where id = :id
      """;

  private static final String WITH_ERINNERUNG =
      """
      select id, start_date, erinnerung_vorlauf
        from sprechtage
       where status = 'VEROEFFENTLICHT'
         and erinnerung_vorlauf <> 'KEINE'
      """;

  private static final String ABSCHLUSS_CANDIDATES =
      """
      select id
        from sprechtage
       where status = 'VEROEFFENTLICHT'
         and start_date <= :heute
      """;

  private static final String ANONYMISIERUNG_CANDIDATES =
      """
      select id
        from sprechtage
       where status <> 'ENTWURF'
         and anonymisiert_am is null
         and start_date <= :spaetestensAm
      """;

  private static final String KLASSEN_OF_ONE =
      """
      select klasse_id
        from sprechtage_klassen
       where sprechtag_id = :id
      """;

  private static final String KLASSEN_OF_ALL =
      """
      select sprechtag_id, klasse_id
        from sprechtage_klassen
      """;

  private final NamedParameterJdbcTemplate jdbc;

  @Override
  public List<SprechtagRow> all() {
    // Two statements instead of a join: the join would multiply every header row per Klasse, and
    // the Klassen are only a list of ids. Two queries for the whole list, not two per row.
    Map<UUID, List<UUID>> klassenBySprechtag = new LinkedHashMap<>();
    jdbc.query(
        KLASSEN_OF_ALL,
        Map.of(),
        rs -> {
          klassenBySprechtag
              .computeIfAbsent(rs.getObject("sprechtag_id", UUID.class), k -> new ArrayList<>())
              .add(rs.getObject("klasse_id", UUID.class));
        });
    return jdbc.query(
        ROWS,
        Map.of(),
        (rs, row) -> {
          UUID id = rs.getObject("id", UUID.class);
          return new SprechtagRow(
              id,
              rs.getString("titel"),
              rs.getDate("start_date").toLocalDate(),
              rs.getTime("start_time").toLocalTime(),
              rs.getTime("end_time").toLocalTime(),
              rs.getString("location"),
              SprechtagStatus.valueOf(rs.getString("status")),
              rs.getString("access_token"),
              klassenBySprechtag.getOrDefault(id, List.of()),
              rs.getObject("anonymisiert_am", LocalDateTime.class));
        });
  }

  @Override
  public Optional<Header> header(SprechtagId id) {
    Map<String, Object> parameter = Map.of("id", id.value());
    // First the Klassen, then the header: that way the record comes into being finished once
    // instead of twice.
    List<UUID> klasseIds = jdbc.queryForList(KLASSEN_OF_ONE, parameter, UUID.class);
    return jdbc
        .query(
            HEADER,
            parameter,
            (rs, row) ->
                new Header(
                    SprechtagId.of(rs.getObject("id", UUID.class)),
                    rs.getString("titel"),
                    rs.getDate("start_date").toLocalDate(),
                    rs.getString("location"),
                    rs.getString("schulkontakt"),
                    SprechtagStatus.valueOf(rs.getString("status")),
                    rs.getString("access_token"),
                    klasseIds,
                    rs.getObject("anonymisiert_am", LocalDateTime.class)))
        .stream()
        .findFirst();
  }

  @Override
  public List<ErinnerungCandidate> withErinnerung() {
    return jdbc.query(
        WITH_ERINNERUNG,
        Map.of(),
        (rs, row) ->
            new ErinnerungCandidate(
                SprechtagId.of(rs.getObject("id", UUID.class)),
                rs.getDate("start_date").toLocalDate(),
                ErinnerungLeadTime.valueOf(rs.getString("erinnerung_vorlauf"))));
  }

  @Override
  public List<SprechtagId> abschlussCandidates(LocalDate today) {
    return jdbc.query(
        ABSCHLUSS_CANDIDATES,
        Map.of("heute", today),
        (rs, row) -> SprechtagId.of(rs.getObject("id", UUID.class)));
  }

  @Override
  public List<SprechtagId> anonymisierungCandidates(LocalDate latestDate) {
    return jdbc.query(
        ANONYMISIERUNG_CANDIDATES,
        Map.of("spaetestensAm", latestDate),
        (rs, row) -> SprechtagId.of(rs.getObject("id", UUID.class)));
  }
}
