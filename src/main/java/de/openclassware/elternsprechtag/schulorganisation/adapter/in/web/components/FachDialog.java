package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;
import java.util.function.BiFunction;

/**
 * Dialog to create or change a Fach: name and Kürzel. Pure display: what is allowed is decided by
 * the use case — a refusal comes back and is shown at the field it concerns, the dialog stays open
 * so that the value can be corrected on the spot.
 */
@CssImport("./styles/components/name-dialog.css")
public class FachDialog extends Dialog {

  /** A refusal of the use case and the field it belongs to. */
  public record Refusal(String text, boolean atKuerzel) {}

  /**
   * @param onSave receives the typed name and Kürzel; returns the refusal, or {@code null} if it
   *     worked — then the dialog closes
   */
  public FachDialog(
      String title,
      String nameLabel,
      String kuerzelLabel,
      String initialName,
      String initialKuerzel,
      String confirmLabel,
      BiFunction<String, String, Refusal> onSave) {
    setHeaderTitle(title);
    addClassName("name-dialog");

    TextField name = new TextField(nameLabel);
    name.addClassName("name-dialog__field");
    name.setValue(initialName == null ? "" : initialName);
    name.setRequired(true);
    name.setAutofocus(true);
    name.setWidthFull();

    TextField kuerzel = new TextField(kuerzelLabel);
    kuerzel.addClassName("name-dialog__field");
    kuerzel.setValue(initialKuerzel == null ? "" : initialKuerzel);
    kuerzel.setRequired(true);
    kuerzel.setWidthFull();

    FormLayout form = new FormLayout(name, kuerzel);
    form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
    add(form);

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm = new Button(confirmLabel);
    confirm.addThemeVariants(ButtonVariant.PRIMARY);
    confirm.addClickShortcut(Key.ENTER);
    confirm.addClickListener(
        _ -> {
          name.setInvalid(false);
          kuerzel.setInvalid(false);
          Refusal refusal = onSave.apply(name.getValue(), kuerzel.getValue());
          if (refusal == null) {
            close();
          } else {
            TextField field = refusal.atKuerzel() ? kuerzel : name;
            field.setErrorMessage(refusal.text());
            field.setInvalid(true);
          }
        });

    getFooter().add(abort, confirm);
  }
}
