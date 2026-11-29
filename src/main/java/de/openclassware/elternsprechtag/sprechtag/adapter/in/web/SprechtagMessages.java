package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStillActiveException;
import de.openclassware.elternsprechtag.sprechtag.domain.RahmenFrozenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHasBuchungenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotLoeschbarException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.StatusTransitionException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.util.ArrayList;
import java.util.List;

/**
 * Übersetzt die fachlichen Weigerungen des Kontexts in i18n-Schlüssel — die des Sprechtag-Aggregats
 * ebenso wie die Vorbedingungen des Stornos.
 *
 * <p>„Gesperrt" allein genügt nicht — `ABDECKUNG.md` verlangt bei jedem dieser Fälle eine
 * <em>Begründung</em>. Die Domäne trägt ihren Grund in der Exception-Meldung, aber die ist für Log
 * und Test geschrieben und geht nicht durch die Übersetzungsdatei; deshalb steht hier die Zuordnung
 * zu dem Text, den der Organizer zu sehen bekommt.
 *
 * <p>Was nicht zugeordnet ist, wird nicht geschluckt: Ein unerwarteter Fehler soll als Fehler
 * sichtbar werden und nicht als freundlicher Hinweis.
 */
final class SprechtagMessages {

  private SprechtagMessages() {}

  /**
   * Was die Oberfläche nach einer Aktion anzeigt: der i18n-Schlüssel und ob es eine Weigerung war
   * ({@code error}) oder nur ein Hinweis.
   */
  record Message(String key, boolean error) {

    static Message error(String key) {
      return new Message(key, true);
    }

    static Message notice(String key) {
      return new Message(key, false);
    }
  }

  /** Ein veröffentlichter Sprechtag ohne einen einzigen Termin (`ABDECKUNG.md` Z. 94). */
  static Message withoutTermine() {
    return Message.notice("sprechtag.notice.no-termine");
  }

  /** Veröffentlicht, aber der Anmeldeschluss ist schon vorbei — der Elternlink bucht nicht. */
  static Message anmeldungAlreadyBeendet() {
    return Message.notice("sprechtag.notice.anmeldung-beendet");
  }

  /**
   * Die Hinweise, die ein gelungenes Veröffentlichen verdient — keine Weigerungen: veröffentlicht
   * ist in beiden Fällen, der Organizer soll nur sehen, was daraus folgt.
   */
  static List<Message> noticesFor(Veroeffentlichen.Result result) {
    List<Message> messages = new ArrayList<>();
    if (result.withoutTermine()) {
      messages.add(withoutTermine());
    }
    if (result.anmeldungAlreadyBeendet()) {
      messages.add(anmeldungAlreadyBeendet());
    }
    return messages;
  }

  /**
   * Zeigt die Meldung an. Die Übersetzung holt sie sich am aufrufenden View — {@code getTranslation}
   * hängt an der Komponente, nicht an dieser Klasse.
   */
  static void show(Component source, Message message) {
    Notification notification = Notification.show(source.getTranslation(message.key()));
    notification.addThemeVariants(
        message.error() ? NotificationVariant.LUMO_ERROR : NotificationVariant.LUMO_CONTRAST);
  }

  /**
   * @return die Begründung zur fachlichen Weigerung
   * @throws RuntimeException die übergebene Ausnahme, wenn sie keine fachliche Weigerung ist
   */
  static Message messageFor(RuntimeException error) {
    if (error instanceof RahmenFrozenException) {
      return Message.error("sprechtag.error.rahmen-frozen");
    }
    if (error instanceof SprechtagHasBuchungenException) {
      return Message.error("sprechtag.error.has-buchungen");
    }
    if (error instanceof SprechtagNotLoeschbarException) {
      return Message.error("sprechtag.error.not-loeschbar");
    }
    if (error instanceof StatusTransitionException) {
      return Message.error("sprechtag.error.status-transition");
    }
    if (error instanceof BuchungNotFoundException) {
      return Message.error("buchung.error.not-found");
    }
    if (error instanceof BuchungAlreadyStorniertException) {
      return Message.error("buchung.error.already-storniert");
    }
    if (error instanceof SprechtagNotVeroeffentlichtException) {
      return Message.error("buchung.error.sprechtag-not-veroeffentlicht");
    }
    if (error instanceof BuchungStillActiveException) {
      return Message.error("buchung.error.still-active");
    }
    if (error instanceof TerminVergebenException) {
      return Message.error("buchung.error.termin-vergeben");
    }
    throw error;
  }
}
