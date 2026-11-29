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
 * Translates the domain refusals of the context into i18n keys — those of the Sprechtag aggregate
 * as well as the preconditions of the Storno.
 *
 * <p>"Locked" alone is not enough — `ABDECKUNG.md` demands a <em>reason</em> in each of these
 * cases. The domain carries its reason in the exception message, but that one is written for log
 * and test and does not go through the translation file; therefore the mapping to the text the
 * Organizer gets to see is here.
 *
 * <p>What is not mapped is not swallowed: an unexpected error is to become visible as an error and
 * not as a friendly notice.
 */
final class SprechtagMessages {

  private SprechtagMessages() {}

  /**
   * What the user interface displays after an action: the i18n key and whether it was a refusal
   * ({@code error}) or only a notice.
   */
  record Message(String key, boolean error) {

    static Message error(String key) {
      return new Message(key, true);
    }

    static Message notice(String key) {
      return new Message(key, false);
    }
  }

  /** A veröffentlichter Sprechtag without a single Termin (`ABDECKUNG.md` line 94). */
  static Message withoutTermine() {
    return Message.notice("sprechtag.notice.no-termine");
  }

  /**
   * Veröffentlicht, but the Anmeldeschluss is already past — the Zugangs-Link accepts no Buchung.
   */
  static Message anmeldungAlreadyBeendet() {
    return Message.notice("sprechtag.notice.anmeldung-beendet");
  }

  /**
   * The notices a successful Veröffentlichen deserves — no refusals: in both cases it is
   * veröffentlicht, the Organizer is only to see what follows from it.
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
   * Displays the message. The translation is fetched at the calling view — {@code getTranslation}
   * hangs on the component, not on this class.
   */
  static void show(Component source, Message message) {
    Notification notification = Notification.show(source.getTranslation(message.key()));
    notification.addThemeVariants(
        message.error() ? NotificationVariant.LUMO_ERROR : NotificationVariant.LUMO_CONTRAST);
  }

  /**
   * @return the reason for the domain refusal
   * @throws RuntimeException the given exception if it is no domain refusal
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
