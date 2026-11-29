package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SendBenachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.domain.AusfallRecorded;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungDue;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagAbgesagt;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Versendet über {@link Benachrichtigungen} und hält den Ausgang je Buchung fest (Issue #110) — der
 * erste Weg, auf dem der Versand zurückschreibt.
 *
 * <p>Bewusst <b>ohne</b> umschließende Transaktion: Der Versand soll keine Datenbankverbindung
 * halten, während er auf den Mailserver wartet (JavaMail wartet voreingestellt unbegrenzt). Das
 * Festhalten danach läuft in einer eigenen Transaktion ({@link ZustellungRecordingService}).
 */
@RequiredArgsConstructor
@Service
class SendBenachrichtigungenService implements SendBenachrichtigungen {

  private final Benachrichtigungen benachrichtigungen;
  private final ZustellungRecordingService zustellungRecording;

  @Override
  public void sendBuchungsbestaetigung(BuchungenConfirmed event) {
    record(
        MailType.BESTAETIGUNG,
        benachrichtigungen.sendBuchungsbestaetigung(event.buchungen(), event.reason()));
  }

  @Override
  public void sendErinnerung(ErinnerungDue event) {
    record(MailType.ERINNERUNG, benachrichtigungen.sendErinnerung(event.buchungen()));
  }

  @Override
  public void sendAbsage(SprechtagAbgesagt event) {
    record(MailType.ABSAGE, benachrichtigungen.sendAbsage(event.sprechtag()));
  }

  @Override
  public void sendAusfall(AusfallRecorded event) {
    record(
        MailType.AUSFALL,
        benachrichtigungen.sendAusfall(event.buchungen(), event.nachbuchbar()));
  }

  private void record(MailType type, List<Dispatch> dispatches) {
    if (!dispatches.isEmpty()) {
      zustellungRecording.record(type, dispatches);
    }
  }
}
