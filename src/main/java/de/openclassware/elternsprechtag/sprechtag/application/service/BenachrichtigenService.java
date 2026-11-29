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
 * Festhalten danach läuft in einer eigenen Transaktion ({@link ZustellungsVermerkService}).
 */
@RequiredArgsConstructor
@Service
class BenachrichtigenService implements SendBenachrichtigungen {

  private final Benachrichtigungen benachrichtigungen;
  private final ZustellungsVermerkService vermerk;

  @Override
  public void sendBuchungsbestaetigung(BuchungenConfirmed vorgang) {
    vermerke(
        MailType.BESTAETIGUNG,
        benachrichtigungen.sendBuchungsbestaetigung(vorgang.buchungen(), vorgang.reason()));
  }

  @Override
  public void sendErinnerung(ErinnerungDue vorgang) {
    vermerke(MailType.ERINNERUNG, benachrichtigungen.sendErinnerung(vorgang.buchungen()));
  }

  @Override
  public void sendAbsage(SprechtagAbgesagt vorgang) {
    vermerke(MailType.ABSAGE, benachrichtigungen.sendAbsage(vorgang.sprechtag()));
  }

  @Override
  public void sendAusfall(AusfallRecorded vorgang) {
    vermerke(
        MailType.AUSFALL,
        benachrichtigungen.sendAusfall(vorgang.buchungen(), vorgang.nachbuchbar()));
  }

  private void vermerke(MailType art, List<Dispatch> versand) {
    if (!versand.isEmpty()) {
      vermerk.vermerke(art, versand);
    }
  }
}
