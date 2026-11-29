package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Fulfills the {@link Benachrichtigungen} port by email. Only passes on: every mail type has its
 * own service, which words, bundles per Schüler at an address, sends and reports the outcome. What
 * of it is recorded is decided by the use case — this adapter knows no persistence.
 */
@RequiredArgsConstructor
@Component
class MailBenachrichtigungen implements Benachrichtigungen {

  private final BuchungsbestaetigungService buchungsbestaetigung;
  private final ErinnerungBenachrichtigungService erinnerung;
  private final AbsageBenachrichtigungService absage;
  private final AusfallBenachrichtigungService ausfall;

  @Override
  public List<Dispatch> sendBuchungsbestaetigung(List<BuchungId> buchungen, Reason reason) {
    return buchungsbestaetigung.send(buchungen, reason);
  }

  @Override
  public List<Dispatch> sendErinnerung(List<BuchungId> buchungen) {
    return erinnerung.send(buchungen);
  }

  @Override
  public List<Dispatch> sendAbsage(SprechtagId sprechtag) {
    return absage.send(sprechtag);
  }

  @Override
  public List<Dispatch> sendAusfall(List<BuchungId> buchungen, boolean nachbuchbar) {
    return ausfall.send(buchungen, nachbuchbar);
  }
}
