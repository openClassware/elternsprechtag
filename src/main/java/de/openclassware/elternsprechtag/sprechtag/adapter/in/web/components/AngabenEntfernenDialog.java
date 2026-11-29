package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;

/**
 * Confirmation before "Angaben entfernen" (Issue #129) — the demand for deletion of a Familie. Like
 * the {@link BuchungStornierenDialog} it identifies the row, here additionally with the Eltern: by
 * them the Organizer recognizes who has demanded the deletion.
 *
 * <p>The notice on further Termine is fixed, without counting: the action concerns exactly one
 * Buchung, the model deliberately knows no identity of a Familie.
 *
 * <p>Pure display component: finished values in, {@link Runnable} on confirmation.
 */
@CssImport("./styles/components/angaben-entfernen-dialog.css")
public class AngabenEntfernenDialog extends Dialog {

  /**
   * @param time already formatted — the time comes in through the central formatter place
   */
  public AngabenEntfernenDialog(
      String schuelerName, String elternName, String time, String lehrkraft, Runnable onConfirm) {
    setHeaderTitle(getTranslation("auswertung.angaben-entfernen.title"));
    addClassName("angaben-entfernen-dialog");

    Div message = new Div();
    message.addClassName("angaben-entfernen-dialog__message");
    message.setText(getTranslation("auswertung.angaben-entfernen.message"));

    Div buchung = new Div();
    buchung.addClassName("angaben-entfernen-dialog__buchung");
    buchung.setText(
        getTranslation(
            "auswertung.angaben-entfernen.buchung", schuelerName, elternName, time, lehrkraft));

    Div further = new Div();
    further.addClassName("angaben-entfernen-dialog__further");
    further.setText(getTranslation("auswertung.angaben-entfernen.further"));

    add(message, buchung, further);

    Button abort = new Button(getTranslation("auswertung.angaben-entfernen.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm =
        new Button(
            getTranslation("auswertung.angaben-entfernen.confirm"),
            _ -> {
              onConfirm.run();
              close();
            });
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);

    getFooter().add(abort, confirm);
  }
}
