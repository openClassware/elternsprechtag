package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Erfüllt den {@link Benachrichtigungen}-Port per E-Mail. Reicht nur durch: Jede Mailart hat ihren
 * eigenen Fachservice, der formuliert, je Kind an einer Adresse bündelt, versendet und den Ausgang
 * meldet. Was davon festgehalten wird, entscheidet der Use Case — dieser Adapter kennt keine
 * Persistenz.
 */
@RequiredArgsConstructor
@Component
class MailBenachrichtigungen implements Benachrichtigungen {

  private final BuchungBestaetigungService bestaetigung;
  private final ErinnerungBenachrichtigungService erinnerung;
  private final AbsageBenachrichtigungService absage;
  private final AusfallBenachrichtigungService ausfall;

  @Override
  public List<Dispatch> sendBuchungsbestaetigung(List<BuchungId> buchungen, Reason anlass) {
    return bestaetigung.bestaetige(buchungen, anlass);
  }

  @Override
  public List<Dispatch> sendErinnerung(List<BuchungId> buchungen) {
    return erinnerung.erinnere(buchungen);
  }

  @Override
  public List<Dispatch> sendAbsage(SprechtagId sprechtag) {
    return absage.benachrichtige(sprechtag);
  }

  @Override
  public List<Dispatch> sendAusfall(List<BuchungId> buchungen, boolean nachbuchbar) {
    return ausfall.benachrichtige(buchungen, nachbuchbar);
  }
}
