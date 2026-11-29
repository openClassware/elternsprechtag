package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import java.util.function.Consumer;

/**
 * Confirmation dialog before the Storno of a Buchung. It <em>identifies</em> the row instead of
 * only warning: Schüler name, time and Lehrkraft are exactly the fields by which the Organizer
 * recognizes the Buchung on the telephone.
 *
 * <p>The checkbox "Angaben der Familie entfernen" is the demand for deletion before the Sprechtag
 * (Issue #129) — deliberately not ticked in advance: they are entfernt on demand, not at every
 * Storno.
 *
 * <p>Pure display component on the model of {@link SprechtagAbsagenDialog}: finished values in, the
 * choice of the checkbox out on confirmation — no decision lies here.
 */
@CssImport("./styles/components/buchung-stornieren-dialog.css")
public class BuchungStornierenDialog extends Dialog {

  /**
   * @param time already formatted — the time comes in through the central formatter place
   * @param onConfirm gets whether the Angaben of the Familie are to be entfernt along with it
   */
  public BuchungStornierenDialog(
      String schuelerName, String time, String lehrkraft, Consumer<Boolean> onConfirm) {
    setHeaderTitle(getTranslation("auswertung.storno.title"));
    addClassName("buchung-stornieren-dialog");

    Div message = new Div();
    message.addClassName("buchung-stornieren-dialog__message");
    message.setText(getTranslation("auswertung.storno.message"));

    Div buchung = new Div();
    buchung.addClassName("buchung-stornieren-dialog__buchung");
    buchung.setText(getTranslation("auswertung.storno.buchung", schuelerName, time, lehrkraft));

    Checkbox angabenEntfernen =
        new Checkbox(getTranslation("auswertung.storno.angaben-entfernen"), false);
    angabenEntfernen.addClassName("buchung-stornieren-dialog__angaben-entfernen");
    angabenEntfernen.setHelperText(getTranslation("auswertung.storno.angaben-entfernen.help"));

    add(message, buchung, angabenEntfernen);

    Button abort = new Button(getTranslation("auswertung.storno.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm =
        new Button(
            getTranslation("auswertung.storno.confirm"),
            _ -> {
              onConfirm.accept(angabenEntfernen.getValue());
              close();
            });
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);

    getFooter().add(abort, confirm);
  }
}
