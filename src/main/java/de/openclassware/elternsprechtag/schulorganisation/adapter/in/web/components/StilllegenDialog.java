package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;

/**
 * Confirmation before every Stilllegen: names the consequence for running Sprechtage (existing
 * Buchungen stay, free Termine are no longer buchbar, nothing is storniert by itself). The
 * Schulorganisation does not ask the Sprechtag for it — the statement holds in general.
 *
 * <p>Reusable for every Stammdatenart: the caller supplies the question and the label of the
 * confirm button (which names the number).
 */
@CssImport("./styles/components/stilllegen-dialog.css")
public class StilllegenDialog extends Dialog {

  public StilllegenDialog(String title, String question, String confirmLabel, Runnable onConfirm) {
    setHeaderTitle(title);
    addClassName("stilllegen-dialog");

    Div questionText = new Div();
    questionText.addClassName("stilllegen-dialog__question");
    questionText.setText(question);

    Div consequence = new Div();
    consequence.addClassName("stilllegen-dialog__consequence");
    consequence.setText(getTranslation("stammdaten.stilllegen.consequence"));
    add(questionText, consequence);

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm =
        new Button(
            confirmLabel,
            _ -> {
              onConfirm.run();
              close();
            });
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);

    getFooter().add(abort, confirm);
  }
}
