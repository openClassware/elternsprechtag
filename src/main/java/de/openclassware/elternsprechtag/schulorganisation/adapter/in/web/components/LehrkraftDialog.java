package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;

/**
 * Dialog to create or change a Lehrkraft: first name, last name and Kürzel. Pure display: what is
 * allowed is decided by the use case — a refusal comes back and is shown at the field it concerns,
 * the dialog stays open so that the value can be corrected on the spot.
 */
@CssImport("./styles/components/name-dialog.css")
public class LehrkraftDialog extends Dialog {

  /** A refusal of the use case and the field it belongs to. */
  public record Refusal(String text, boolean atKuerzel) {}

  /** What the dialog hands to the caller on confirm. */
  public record Input(String firstName, String lastName, String kuerzel) {}

  /** Reacts to the confirmed input. */
  @FunctionalInterface
  public interface Save {

    /** @return the refusal, or {@code null} if it worked — then the dialog closes */
    Refusal apply(Input input);
  }

  /** The texts of the dialog. */
  public record Labels(
      String title, String firstName, String lastName, String kuerzel, String confirm) {}

  public LehrkraftDialog(Labels labels, Input initial, Save onSave) {
    setHeaderTitle(labels.title());
    addClassName("name-dialog");

    TextField firstName = field(labels.firstName(), initial.firstName());
    firstName.setAutofocus(true);
    TextField lastName = field(labels.lastName(), initial.lastName());
    TextField kuerzel = field(labels.kuerzel(), initial.kuerzel());

    FormLayout form = new FormLayout(firstName, lastName, kuerzel);
    form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
    add(form);

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm = new Button(labels.confirm());
    confirm.addThemeVariants(ButtonVariant.PRIMARY);
    confirm.addClickShortcut(Key.ENTER);
    confirm.addClickListener(
        _ -> {
          firstName.setInvalid(false);
          kuerzel.setInvalid(false);
          Refusal refusal =
              onSave.apply(
                  new Input(firstName.getValue(), lastName.getValue(), kuerzel.getValue()));
          if (refusal == null) {
            close();
          } else {
            TextField target = refusal.atKuerzel() ? kuerzel : firstName;
            target.setErrorMessage(refusal.text());
            target.setInvalid(true);
          }
        });

    getFooter().add(abort, confirm);
  }

  private static TextField field(String label, String initial) {
    TextField field = new TextField(label);
    field.addClassName("name-dialog__field");
    field.setValue(initial == null ? "" : initial);
    field.setRequired(true);
    field.setWidthFull();
    return field;
  }
}
