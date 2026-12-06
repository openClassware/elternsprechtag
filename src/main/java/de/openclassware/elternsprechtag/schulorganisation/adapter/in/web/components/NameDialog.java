package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.TextField;
import java.util.function.Function;

/**
 * Dialog to create or rename a Stammdatum that is made of a single name (a Klasse). Pure display:
 * what is allowed is decided by the use case — a refusal comes back as text and is shown at the
 * field, the dialog stays open so that the name can be corrected on the spot.
 */
@CssImport("./styles/components/name-dialog.css")
public class NameDialog extends Dialog {

  /**
   * @param onSave receives the typed name; returns the reason of a refusal, or {@code null} if it
   *     worked — then the dialog closes
   */
  public NameDialog(
      String title,
      String fieldLabel,
      String initialName,
      String confirmLabel,
      Function<String, String> onSave) {
    setHeaderTitle(title);
    addClassName("name-dialog");

    TextField name = new TextField(fieldLabel);
    name.addClassName("name-dialog__field");
    name.setValue(initialName == null ? "" : initialName);
    name.setRequired(true);
    name.setAutofocus(true);
    name.setWidthFull();
    add(name);

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm = new Button(confirmLabel);
    confirm.addThemeVariants(ButtonVariant.PRIMARY);
    confirm.addClickShortcut(com.vaadin.flow.component.Key.ENTER);
    confirm.addClickListener(
        _ -> {
          String refusal = onSave.apply(name.getValue());
          if (refusal == null) {
            close();
          } else {
            name.setErrorMessage(refusal);
            name.setInvalid(true);
          }
        });

    getFooter().add(abort, confirm);
  }
}
