package de.openclassware.elternsprechtag.sprechtag;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test-Attrappe des {@link Benachrichtigungen}-Ports für die Use-Case-Tests: bündelt wie der echte
 * Versand je Adresse und Kind zu einer Nachricht (ADR 0007), verschickt aber nichts. Eine Adresse in
 * {@link #scheitertFuer} meldet {@link ZustellungResult#FEHLGESCHLAGEN}, jede andere
 * {@link ZustellungResult#ABGESCHICKT}.
 *
 * <p>Formulierung und Text prüfen die Versand-Tests unter {@code adapter.out.mail} gegen den echten
 * Adapter; hier geht es nur darum, was der Use Case aus dem Ergebnis macht.
 */
public class FakeBenachrichtigungen implements Benachrichtigungen {

  public final Set<String> failsFor = new HashSet<>();

  private final BuchungQueries buchungQueries;

  private record Empfaenger(String elternEmail, String schuelerName, String klasse) {}

  public FakeBenachrichtigungen(BuchungQueries buchungQueries) {
    this.buchungQueries = buchungQueries;
  }

  public void reset() {
    failsFor.clear();
  }

  @Override
  public List<Dispatch> sendBuchungsbestaetigung(List<BuchungId> buchungen, Reason reason) {
    return byEmpfaenger(buchungQueries.receipts(buchungen));
  }

  @Override
  public List<Dispatch> sendErinnerung(List<BuchungId> buchungen) {
    return byEmpfaenger(buchungQueries.receipts(buchungen));
  }

  @Override
  public List<Dispatch> sendAbsage(SprechtagId sprechtag) {
    return byEmpfaenger(buchungQueries.activeReceipts(sprechtag));
  }

  @Override
  public List<Dispatch> sendAusfall(List<BuchungId> buchungen, boolean nachbuchbar) {
    return byEmpfaenger(buchungQueries.receipts(buchungen));
  }

  private List<Dispatch> byEmpfaenger(List<ReceiptRow> rows) {
    Map<Empfaenger, List<BuchungId>> groups = new LinkedHashMap<>();
    for (ReceiptRow row : rows) {
      groups
          .computeIfAbsent(
              new Empfaenger(row.elternEmail(), row.schuelerName(), row.klasse()),
              k -> new ArrayList<>())
          .add(row.buchung());
    }
    List<Dispatch> dispatches = new ArrayList<>();
    groups.forEach(
        (empfaenger, ids) ->
            dispatches.add(
                new Dispatch(
                    ids,
                    failsFor.contains(empfaenger.elternEmail())
                        ? ZustellungResult.FEHLGESCHLAGEN
                        : ZustellungResult.ABGESCHICKT)));
    return dispatches;
  }
}
