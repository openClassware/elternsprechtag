package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who gets a message: per Sprechtag one Schüler at one address (ADR 0007). The Buchungen of a
 * Schüler with several Lehrkräfte share one message; siblings and Familien at the same address —
 * for instance the Stellvertreteradresse of the school — each get one of their own.
 *
 * <p>Absage, Erinnerung and Ausfall group by this one key, so that a later notion of Familie or
 * Buchungsvorgang replaces it in exactly one place.
 */
record Empfaenger(UUID sprechtagId, String elternEmail, String schuelerName, String klasse) {

  /** Groups the receipts per Empfänger, in the order of their first appearance. */
  static Map<Empfaenger, List<ReceiptRow>> group(List<ReceiptRow> rows) {
    Map<Empfaenger, List<ReceiptRow>> groups = new LinkedHashMap<>();
    for (ReceiptRow row : rows) {
      groups
          .computeIfAbsent(
              new Empfaenger(
                  row.sprechtagId(), row.elternEmail(), row.schuelerName(), row.klasse()),
              k -> new ArrayList<>())
          .add(row);
    }
    return groups;
  }
}
