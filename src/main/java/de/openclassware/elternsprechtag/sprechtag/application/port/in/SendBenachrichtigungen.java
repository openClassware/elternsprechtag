package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.AusfallRecorded;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungDue;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagAbgesagt;

/**
 * Use case: send the Familien a Benachrichtigung about a committed operation and record whom the
 * message reached (Issue #110). No button: it is triggered exclusively after the commit of the
 * operation, through its bundled domain event.
 *
 * <p>Every method is best-effort and does not throw because of a single address. What fails stands
 * afterwards as a fehlgeschlagene Zustellung at the affected Buchungen.
 */
public interface SendBenachrichtigungen {

  void sendBuchungsbestaetigung(BuchungenConfirmed domainEvent);

  void sendErinnerung(ErinnerungDue domainEvent);

  void sendAbsage(SprechtagAbgesagt domainEvent);

  void sendAusfall(AusfallRecorded domainEvent);
}
