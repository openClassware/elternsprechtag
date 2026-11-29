package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Nachricht;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Formuliert die Erinnerungsmail vor dem Sprechtag und übergibt sie als fertige {@link Nachricht}
 * an den {@link BenachrichtigungSender}-Port — drittes Geschwister neben
 * {@link AbsageBenachrichtigungService} und {@link BuchungBestaetigungService}. Ausgelöst wird sie
 * über {@link MailBenachrichtigungen}, nach dem Ereignis, das {@code SendErinnerungenService} am
 * Ende eines Scheduler-Laufs veröffentlicht.
 *
 * <p>Ein Lauf erinnert typischerweise mehrere Familien an mehreren Sprechtagen in einem Zug; die
 * Buchungen werden deshalb erst je {@link Empfaenger} gruppiert — ein Kind mit mehreren Terminen am
 * selben Sprechtag bekommt eine Mail, keine je Termin; Geschwister an derselben Adresse je eine
 * eigene (ADR 0007).
 */
@RequiredArgsConstructor
@Service
@Slf4j
class ErinnerungBenachrichtigungService {

  private static final Locale LOCALE = Locale.GERMANY;

  private final BuchungQueries buchungsAnsichten;
  private final SprechtagQueries sprechtagAnsichten;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;

  /** Ein erinnerter Termin dieses Kindes an diesem Sprechtag. */
  private record ErinnerungsPosition(LocalTime zeit, String lehrkraft, String fach) {}

  /**
   * Erinnert die Familien genau dieser Buchungen — je Sprechtag, Adresse und Kind eine Nachricht.
   * Eine leere Id-Liste oder durchweg unbekannte Ids führen zu keinem Sende-Aufruf und zu keinem
   * Fehler. Der Versand ist best-effort: Scheitert der Sender, wird der Fehler protokolliert, als
   * {@link ZustellungResult#FEHLGESCHLAGEN} gemeldet und mit den übrigen Gruppen fortgefahren; fehlt
   * der Sprechtag inzwischen, entsteht für die Gruppe gar keine Nachricht.
   *
   * @return je verschickter oder gescheiterter Nachricht die Buchungen, die sie trug
   */
  public List<Dispatch> erinnere(List<BuchungId> buchungIds) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    List<ReceiptRow> zeilen = buchungsAnsichten.receipts(buchungIds);
    if (zeilen.isEmpty()) {
      return List.of();
    }

    Map<Empfaenger, List<ReceiptRow>> gruppen = Empfaenger.gruppiere(zeilen);

    // Je Sprechtag genau einmal geladen: Ein Lauf erinnert typischerweise viele Familien
    // desselben Sprechtags, und der Kopf ändert sich nicht zwischen zwei Gruppen.
    Map<UUID, Optional<SprechtagQueries.Header>> koepfe = new LinkedHashMap<>();
    List<Dispatch> versand = new ArrayList<>();
    for (Map.Entry<Empfaenger, List<ReceiptRow>> gruppe : gruppen.entrySet()) {
      Optional<SprechtagQueries.Header> kopf =
          koepfe.computeIfAbsent(
              gruppe.getKey().sprechtagId(),
              id -> sprechtagAnsichten.header(SprechtagId.of(id)));
      sendeAn(gruppe.getKey(), gruppe.getValue(), kopf).ifPresent(versand::add);
    }
    return versand;
  }

  private Optional<Dispatch> sendeAn(
      Empfaenger empfaenger, List<ReceiptRow> zeilen, Optional<SprechtagQueries.Header> kopf) {
    if (kopf.isEmpty()) {
      log.warn("Erinnerung an {} übersprungen: Sprechtag nicht mehr gefunden", empfaenger.elternEmail());
      return Optional.empty();
    }
    List<BuchungId> buchungen = zeilen.stream().map(ReceiptRow::buchung).toList();
    try {
      String datum = Formats.dateLong(kopf.get().date());
      String betreff =
          i18n.getTranslation("erinnerung.mail.subject", LOCALE, kopf.get().title(), datum);
      String text = baueText(kopf.get(), datum, empfaenger, positionen(zeilen));
      sender.sende(new Nachricht(empfaenger.elternEmail(), betreff, text));
      return Optional.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      log.warn("Erinnerung an {} fehlgeschlagen: {}", empfaenger.elternEmail(), e.getMessage());
      return Optional.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  private List<ErinnerungsPosition> positionen(List<ReceiptRow> zeilen) {
    List<ErinnerungsPosition> positionen = new ArrayList<>();
    for (ReceiptRow zeile : zeilen) {
      positionen.add(new ErinnerungsPosition(zeile.time(), zeile.lehrkraftName(), zeile.fach()));
    }
    return positionen;
  }

  /**
   * Setzt den Fließtext aus den i18n-Bausteinen zusammen — Spiegelbild von
   * {@code BuchungBestaetigungService.baueText}, ohne Notiz: Die Erinnerung fasst nur zusammen,
   * was bereits bestätigt ist.
   */
  private String baueText(
      SprechtagQueries.Header sprechtag,
      String datum,
      Empfaenger empfaenger,
      List<ErinnerungsPosition> termine) {
    List<String> absaetze = new ArrayList<>();
    absaetze.add(i18n.getTranslation("erinnerung.mail.greeting", LOCALE));
    absaetze.add(i18n.getTranslation("erinnerung.mail.intro", LOCALE, sprechtag.title(), datum));

    List<String> kopf = new ArrayList<>();
    kopf.add(i18n.getTranslation("erinnerung.mail.sprechtag", LOCALE, sprechtag.title(), datum));
    if (hatInhalt(sprechtag.location())) {
      kopf.add(i18n.getTranslation("erinnerung.mail.location", LOCALE, sprechtag.location().trim()));
    }
    kopf.add(
        i18n.getTranslation(
            "erinnerung.mail.schueler", LOCALE, empfaenger.schuelerName(), empfaenger.klasse()));
    absaetze.add(String.join("\n", kopf));

    List<String> liste = new ArrayList<>();
    liste.add(i18n.getTranslation("erinnerung.mail.termine", LOCALE));
    for (ErinnerungsPosition termin : termine) {
      liste.add(
          i18n.getTranslation(
              "erinnerung.mail.termin", LOCALE, Formats.time(termin.zeit()), termin.lehrkraft(), termin.fach()));
    }
    absaetze.add(String.join("\n", liste));

    absaetze.add(
        i18n.getTranslation(
            "erinnerung.mail.schulkontakt", LOCALE, sprechtag.schulkontakt().trim()));
    absaetze.add(i18n.getTranslation("erinnerung.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", absaetze);
  }

  private static boolean hatInhalt(String wert) {
    return wert != null && !wert.isBlank();
  }
}
