package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.Availability;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The read side of the Buchungen. Every statement exclusively reads the frozen columns of the
 * Buchung and at most joins {@code termin} — never into the Stammdaten. That way the Auswertung of
 * a past Sprechtag stays unaffected by a later import (ADR 0003).
 */
@RequiredArgsConstructor
@Component
class BuchungQueriesJdbcAdapter implements BuchungQueries {

  /**
   * "Active Buchungen of this Sprechtag" — the same restriction in three statements. Written once
   * so that a later addition is not forgotten in two of three places.
   */
  private static final String ACTIVE_OF_SPRECHTAG =
      """
        from buchungen b
        join termin t on t.id = b.termin_id
       where t.sprechtag_id = :sprechtagId
         and b.status = 'ZUGESAGT'
      """;

  /**
   * Buchungen that hold and stornierte ones — the Auswertung separates them itself (Issue #129).
   */
  private static final String BUCHUNGEN_FOR_AUSWERTUNG =
      """
      select b.id                as buchung_id,
             b.lehrkraft_id      as lehrkraft_id,
             b.lehrkraft_name    as lehrkraft_name,
             b.lehrkraft_kuerzel as lehrkraft_kuerzel,
             t.startzeit         as startzeit,
             b.schueler_name     as schueler_name,
             b.klasse_name       as klasse_name,
             b.fach_name         as fach_name,
             b.eltern_name       as eltern_name,
             b.notiz             as notiz,
             b.status            as status,
             b.anonymisiert_am   as anonymisiert_am,
             t.verfuegbarkeit    as verfuegbarkeit
        from buchungen b
        join termin t on t.id = b.termin_id
       where t.sprechtag_id = :sprechtagId
       order by t.startzeit, b.erstellt_am
      """;

  /**
   * The columns of a receipt — for the receipts of a Buchungsvorgang as well as for those of a
   * whole Sprechtag.
   */
  private static final String RECEIPT_COLUMNS =
      """
      select b.id              as buchung_id,
             t.sprechtag_id    as sprechtag_id,
             t.startzeit       as startzeit,
             b.lehrkraft_name  as lehrkraft_name,
             b.fach_name       as fach_name,
             b.notiz           as notiz,
             b.eltern_name     as eltern_name,
             b.schueler_name   as schueler_name,
             b.eltern_email    as eltern_email,
             b.klasse_name     as klasse_name
      """;

  private static final String RECEIPTS =
      RECEIPT_COLUMNS
          + """
        from buchungen b
        join termin t on t.id = b.termin_id
       where b.id in (:ids)
       order by t.startzeit
      """;

  private static final String ACTIVE_RECEIPTS =
      RECEIPT_COLUMNS
          + ACTIVE_OF_SPRECHTAG
          + " order by "
          + EmpfaengerKey.COLUMNS
          + ", t.startzeit";

  private static final String ACTIVE_EMPFAENGER_COUNT =
      "select count(distinct (" + EmpfaengerKey.COLUMNS + "))" + ACTIVE_OF_SPRECHTAG;

  private static final String ACTIVE_BUCHUNGEN_WITHOUT_ERINNERUNG =
      "select b.id as buchung_id"
          + ACTIVE_OF_SPRECHTAG
          + "  and b.erinnerung_versendet_am is null";

  /**
   * "This Familie did not get the message, and that still concerns someone" (Issue #110) — the same
   * rule for the list in the Auswertung and the number in the overview, written once. An Ausfall
   * message stays at its stornierte Buchung: that one became entfallen precisely because of it.
   * Every other falls away with the Storno, as does everything anonymisiert.
   */
  private static final String NOT_REACHED =
      """
        from zustellungen z
        join buchungen b on b.id = z.buchung_id
        join termin t on t.id = b.termin_id
       where z.ergebnis = 'FEHLGESCHLAGEN'
         and b.anonymisiert_am is null
         and (b.status = 'ZUGESAGT' or z.art = 'AUSFALL')
      """;

  /**
   * One row per message. A message is one type to one Empfänger at one point in time — all its
   * Buchungen share it because the dispatch records them in one go. The Eltern names stay a list: a
   * Nachtragen for the same Schüler can spell them differently.
   */
  private static final String NOT_REACHED_OF_SPRECHTAG =
      """
      select z.art                                            as art,
             z.zeitpunkt                                      as zeitpunkt,
             b.eltern_email                                   as eltern_email,
             b.schueler_name                                  as schueler_name,
             b.klasse_name                                    as klasse_name,
             array_agg(distinct b.eltern_name order by b.eltern_name) as eltern_namen
      """
          + NOT_REACHED
          + " and t.sprechtag_id = :sprechtagId"
          + " group by z.art, z.zeitpunkt, "
          + EmpfaengerKey.COLUMNS
          + " order by z.zeitpunkt, "
          + EmpfaengerKey.COLUMNS
          + ", z.art";

  private static final String NOT_REACHED_BY_SPRECHTAG =
      "select t.sprechtag_id as sprechtag_id,"
          + " count(distinct (z.art, z.zeitpunkt, "
          + EmpfaengerKey.COLUMNS
          + ")) as anzahl"
          + NOT_REACHED
          + " group by t.sprechtag_id";

  private final NamedParameterJdbcTemplate jdbc;

  @Override
  public List<AuswertungRow> buchungenForAuswertung(SprechtagId sprechtag) {
    return jdbc.query(
        BUCHUNGEN_FOR_AUSWERTUNG,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) ->
            new AuswertungRow(
                rs.getObject("buchung_id", UUID.class),
                rs.getObject("lehrkraft_id", UUID.class),
                rs.getString("lehrkraft_name"),
                rs.getString("lehrkraft_kuerzel"),
                rs.getTimestamp("startzeit").toLocalDateTime().toLocalTime(),
                rs.getString("schueler_name"),
                rs.getString("klasse_name"),
                rs.getString("fach_name"),
                rs.getString("eltern_name"),
                rs.getString("notiz"),
                BuchungStatus.STORNIERT.name().equals(rs.getString("status")),
                Availability.ENTFAELLT.name().equals(rs.getString("verfuegbarkeit")),
                timestamp(rs.getTimestamp("anonymisiert_am"))));
  }

  private static LocalDateTime timestamp(Timestamp value) {
    return value == null ? null : value.toLocalDateTime();
  }

  @Override
  public List<ReceiptRow> receipts(List<BuchungId> buchungen) {
    if (buchungen.isEmpty()) {
      // An empty IN would not be valid SQL — and without a Buchung there is nothing to give a
      // receipt for anyway.
      return List.of();
    }
    List<UUID> ids = buchungen.stream().map(BuchungId::value).toList();
    return jdbc.query(RECEIPTS, Map.of("ids", ids), BuchungQueriesJdbcAdapter::receipt);
  }

  @Override
  public List<ReceiptRow> activeReceipts(SprechtagId sprechtag) {
    return jdbc.query(
        ACTIVE_RECEIPTS,
        Map.of("sprechtagId", sprechtag.value()),
        BuchungQueriesJdbcAdapter::receipt);
  }

  private static ReceiptRow receipt(ResultSet rs, int row) throws SQLException {
    return new ReceiptRow(
        BuchungId.of(rs.getObject("buchung_id", UUID.class)),
        rs.getObject("sprechtag_id", UUID.class),
        rs.getTimestamp("startzeit").toLocalDateTime().toLocalTime(),
        rs.getString("lehrkraft_name"),
        rs.getString("fach_name"),
        rs.getString("notiz"),
        rs.getString("eltern_name"),
        rs.getString("schueler_name"),
        rs.getString("eltern_email"),
        rs.getString("klasse_name"));
  }

  @Override
  public long countActiveEmpfaenger(SprechtagId sprechtag) {
    Long count =
        jdbc.queryForObject(
            ACTIVE_EMPFAENGER_COUNT, Map.of("sprechtagId", sprechtag.value()), Long.class);
    return count == null ? 0L : count;
  }

  @Override
  public List<BuchungId> activeBuchungenWithoutErinnerung(SprechtagId sprechtag) {
    return jdbc.query(
        ACTIVE_BUCHUNGEN_WITHOUT_ERINNERUNG,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) -> BuchungId.of(rs.getObject("buchung_id", UUID.class)));
  }

  @Override
  public List<NotReachedRow> notReached(SprechtagId sprechtag) {
    return jdbc.query(
        NOT_REACHED_OF_SPRECHTAG,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) ->
            new NotReachedRow(
                MailType.valueOf(rs.getString("art")),
                rs.getTimestamp("zeitpunkt").toLocalDateTime(),
                rs.getString("eltern_email"),
                rs.getString("schueler_name"),
                rs.getString("klasse_name"),
                List.of((String[]) rs.getArray("eltern_namen").getArray())));
  }

  @Override
  public Map<UUID, Integer> notReachedBySprechtag() {
    Map<UUID, Integer> counts = new HashMap<>();
    jdbc.query(
        NOT_REACHED_BY_SPRECHTAG,
        Map.of(),
        rs -> {
          counts.put(rs.getObject("sprechtag_id", UUID.class), rs.getInt("anzahl"));
        });
    return counts;
  }
}
