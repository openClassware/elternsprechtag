package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * "&lt;Fach&gt; – Lehraufträge stilllegen": the Klassen of one Fach of a Lehrkraft as checkboxes,
 * the consequence for running Sprechtage, and a confirm button that names the number. Nothing is
 * preselected; without a mark there is nothing to confirm.
 */
@CssImport("./styles/components/stilllegen-dialog.css")
public class LehrauftraegeStilllegenDialog extends Dialog {

  /**
   * @param klassen the Lehrauftrag id and the name of its Klasse, in the order to show them
   * @param onConfirm gets the ids of the marked Lehraufträge
   */
  public LehrauftraegeStilllegenDialog(
      String title, Map<UUID, String> klassen, Consumer<List<UUID>> onConfirm) {
    setHeaderTitle(title);
    addClassName("stilllegen-dialog");

    Div question = new Div();
    question.addClassName("stilllegen-dialog__question");
    question.setText(getTranslation("stammdaten.lehrauftraege.stilllegen.question"));

    CheckboxGroup<UUID> choice = new CheckboxGroup<>();
    choice.setAriaLabel(getTranslation("stammdaten.lehrauftraege.stilllegen.question"));
    choice.setItems(klassen.keySet());
    choice.setItemLabelGenerator(klassen::get);

    Div consequence = new Div();
    consequence.addClassName("stilllegen-dialog__consequence");
    consequence.setText(getTranslation("stammdaten.stilllegen.consequence"));
    add(question, choice, consequence);

    Button abort = new Button(getTranslation("stammdaten.dialog.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    Button confirm = new Button();
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    confirm.addClickListener(
        _ -> {
          // In the order of the list, not of the clicks.
          onConfirm.accept(klassen.keySet().stream().filter(choice.getValue()::contains).toList());
          close();
        });
    choice.addValueChangeListener(_ -> updateConfirm(confirm, choice.getValue().size()));
    updateConfirm(confirm, 0);

    getFooter().add(abort, confirm);
  }

  private void updateConfirm(Button confirm, int count) {
    confirm.setText(getTranslation("stammdaten.lehrauftraege.stilllegen.confirm", count));
    confirm.setEnabled(count > 0);
  }
}
