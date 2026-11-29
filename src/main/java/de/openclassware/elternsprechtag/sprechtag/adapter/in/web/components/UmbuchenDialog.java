package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.SlotOption;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Dialog vor dem Umbuchen einer Buchung: benennt Schüler/in und Lehrkraft und bietet die freien
 * Slots derselben Lehrkraft zur Wahl — nach dem Muster von {@link BuchungStornierenDialog}. Reine
 * Anzeige-Komponente: fertige Werte herein, die gewählte Termin-Id bei Bestätigung heraus, keine
 * Entscheidung liegt hier.
 */
@CssImport("./styles/components/umbuchen-dialog.css")
public class UmbuchenDialog extends Dialog {

  public UmbuchenDialog(
      String schuelerName, String lehrkraft, List<SlotOption> options, Consumer<UUID> onConfirm) {
    setHeaderTitle(getTranslation("auswertung.umbuchen.title"));
    addClassName("umbuchen-dialog");

    Div message = new Div();
    message.addClassName("umbuchen-dialog__message");
    message.setText(getTranslation("auswertung.umbuchen.message", schuelerName, lehrkraft));
    add(message);

    Button confirm = new Button(getTranslation("auswertung.umbuchen.confirm"));
    confirm.addThemeVariants(ButtonVariant.PRIMARY);

    if (options.isEmpty()) {
      Div empty = new Div();
      empty.addClassName("umbuchen-dialog__empty");
      empty.setText(getTranslation("auswertung.umbuchen.no-slots"));
      add(empty);
      confirm.setEnabled(false);
    } else {
      ComboBox<SlotOption> selection = new ComboBox<>();
      selection.addClassName("umbuchen-dialog__selection");
      selection.setLabel(getTranslation("auswertung.umbuchen.slot-label"));
      selection.setPlaceholder(getTranslation("auswertung.umbuchen.slot-placeholder"));
      selection.setItems(options);
      selection.setItemLabelGenerator(option -> Formats.time(option.time()));
      selection.addValueChangeListener(
          event -> confirm.setEnabled(event.getValue() != null));
      confirm.setEnabled(false);
      add(selection);

      confirm.addClickListener(
          _ -> {
            SlotOption selected = selection.getValue();
            if (selected == null) {
              return;
            }
            onConfirm.accept(selected.terminId());
            close();
          });
    }

    Button abort = new Button(getTranslation("auswertung.umbuchen.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);

    getFooter().add(abort, confirm);
  }
}
