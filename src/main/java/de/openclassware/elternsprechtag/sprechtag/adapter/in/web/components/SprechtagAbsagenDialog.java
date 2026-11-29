package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;

/**
 * Bestätigungsdialog vor der Absage eines Sprechtags. Nennt den Titel des Sprechtags und die Anzahl
 * der betroffenen Kinder (aktive Buchungen, je Adresse und Kind einmal) und ruft bei Bestätigung den
 * übergebenen Callback auf. Bleibt eine reine Anzeige-Komponente: Zähl-/Entscheidungslogik liegt im
 * Presenter/Service, hier kommen nur die fertigen Werte an.
 */
@CssImport("./styles/components/sprechtag-absagen-dialog.css")
public class SprechtagAbsagenDialog extends Dialog {

  public SprechtagAbsagenDialog(String title, long affectedEmpfaenger, Runnable onConfirm) {
    setHeaderTitle(getTranslation("manage-sprechtag.absagen.title"));
    addClassName("sprechtag-absagen-dialog");

    Div message = new Div();
    message.addClassName("sprechtag-absagen-dialog__message");
    message.setText(getTranslation("manage-sprechtag.absagen.message", title));

    Div affected = new Div();
    affected.addClassName("sprechtag-absagen-dialog__affected");
    affected.setText(getTranslation("manage-sprechtag.absagen.affected", affectedEmpfaenger));

    add(message, affected);

    Button abort = new Button(getTranslation("manage-sprechtag.absagen.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm =
        new Button(
            getTranslation("manage-sprechtag.absagen.confirm"),
            _ -> {
              onConfirm.run();
              close();
            });
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);

    getFooter().add(abort, confirm);
  }
}
