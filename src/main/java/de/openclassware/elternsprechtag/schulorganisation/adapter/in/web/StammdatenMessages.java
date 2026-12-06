package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException;

/**
 * Translates the domain refusals of the Stammdatenpflege into i18n keys — "failed" alone is not
 * enough, the Organizer has to learn <em>what</em> collides and what to do about it.
 *
 * <p>What is not mapped is not swallowed: an unexpected error stays an error and does not turn
 * into a friendly notice. The pages for Fächer, Lehrkräfte and Lehraufträge map their refusals
 * here as well.
 */
final class StammdatenMessages {

  private StammdatenMessages() {}

  /**
   * What the interface shows after an action: the i18n key, up to two text parameters (the name
   * or number concerned), whether it was a refusal and — for a refusal — whether it belongs at the
   * Kürzel field of a dialog instead of the name field.
   */
  record Message(
      String key, String parameter, String secondParameter, boolean error, boolean atKuerzel) {

    static Message error(String key, String parameter) {
      return new Message(key, parameter, null, true, false);
    }

    /** A refusal that belongs at the Kürzel field. */
    static Message errorAtKuerzel(String key, String parameter) {
      return new Message(key, parameter, null, true, true);
    }

    static Message notice(String key, String parameter) {
      return new Message(key, parameter, null, false, false);
    }

    /** A notice that talks about two numbers or names. */
    static Message notice(String key, String parameter, String secondParameter) {
      return new Message(key, parameter, secondParameter, false, false);
    }

    /** The text in the language of the component. */
    String text(Component source) {
      if (secondParameter != null) {
        return source.getTranslation(key, parameter, secondParameter);
      }
      return parameter == null
          ? source.getTranslation(key)
          : source.getTranslation(key, parameter);
    }
  }

  /** Shows the message as a notification next to the view. */
  static void show(Component source, Message message) {
    Notification notification = Notification.show(message.text(source));
    notification.addThemeVariants(
        message.error() ? NotificationVariant.LUMO_ERROR : NotificationVariant.LUMO_CONTRAST);
  }

  /**
   * @param name the name the user typed or clicked — what the message talks about
   * @return the reason for the domain refusal
   * @throws RuntimeException the given exception if it is no domain refusal
   */
  static Message messageFor(RuntimeException error, String name) {
    if (error instanceof DuplicateStammdatumException duplicate) {
      return switch (duplicate.merkmal()) {
        case KLASSE_NAME -> Message.error("stammdaten.error.duplicate.klasse-name", name);
        case FACH_NAME -> Message.error("stammdaten.error.duplicate.fach-name", name);
        case FACH_KUERZEL ->
            Message.errorAtKuerzel("stammdaten.error.duplicate.fach-kuerzel", name);
        case LEHRKRAFT_KUERZEL ->
            Message.errorAtKuerzel("stammdaten.error.duplicate.lehrkraft-kuerzel", name);
        case LEHRAUFTRAG -> Message.error("stammdaten.error.duplicate.lehrauftrag", name);
      };
    }
    if (error instanceof StammdatumStillgelegtException) {
      return Message.error("stammdaten.error.stillgelegt", name);
    }
    if (error instanceof StammdatumNotFoundException) {
      return Message.error("stammdaten.error.not-found", name);
    }
    if (error instanceof IllegalArgumentException) {
      return Message.error("stammdaten.error.required", name);
    }
    throw error;
  }
}
