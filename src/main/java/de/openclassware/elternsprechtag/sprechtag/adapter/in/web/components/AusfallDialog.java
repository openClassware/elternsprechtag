package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.Offer;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotState;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Dialog of the bulk action "Lehrkraft fällt aus" (Issue #156): shows all Slots of the Lehrkraft at
 * this Sprechtag — buchbar, vergeben or already entfallen —, lets the user select a subset or,
 * through "alle auswählen", the all-day case, and shows before confirming how many Termine and
 * (estimated) how many Schüler are affected.
 *
 * <p>The selection decision itself lies in the Vaadin-free {@link AusfallSelection} model this
 * dialog holds; it only renders what that delivers. Finished Slots in, the selected Termin ids out
 * on confirmation.
 */
@CssImport("./styles/components/ausfall-dialog.css")
public class AusfallDialog extends Dialog {

  private final AusfallSelection selection;
  private final Div rows = new Div();
  private final Span summary = new Span();
  private final Button confirm = new Button();

  public AusfallDialog(String lehrkraftName, Offer offer, Consumer<List<UUID>> onConfirm) {
    List<SlotRow> slots = offer.slots();
    this.selection = new AusfallSelection(slots);
    setHeaderTitle(getTranslation("auswertung.ausfall.title"));
    addClassName("ausfall-dialog");

    Div message = new Div();
    message.addClassName("ausfall-dialog__message");
    message.setText(getTranslation("auswertung.ausfall.message", lehrkraftName));
    add(message);

    Button abort = new Button(getTranslation("auswertung.ausfall.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);
    confirm.setText(getTranslation("auswertung.ausfall.confirm"));

    if (slots.isEmpty()) {
      Div empty = new Div();
      empty.addClassName("ausfall-dialog__empty");
      empty.setText(getTranslation("auswertung.ausfall.no-slots"));
      add(empty);
      confirm.setEnabled(false);
      getFooter().add(abort, confirm);
      return;
    }

    Checkbox selectAll = new Checkbox(getTranslation("auswertung.ausfall.select-all"));
    selectAll.addClassName("ausfall-dialog__select-all");
    selectAll.addValueChangeListener(
        event -> {
          if (Boolean.TRUE.equals(event.getValue())) {
            selection.selectAll();
          } else {
            selection.selectNone();
          }
          render();
        });
    add(selectAll);

    rows.addClassName("ausfall-dialog__rows");
    add(rows);

    summary.addClassName("ausfall-dialog__summary");
    add(summary);

    // What the Familien get with the mail before the school office confirms (Issue #109): after the
    // Anmeldeschluss they cannot make a new Buchung themselves, and the calls arrive at the school.
    Div nachbuchen = new Div();
    nachbuchen.addClassName("ausfall-dialog__nachbuchen");
    nachbuchen.setText(
        getTranslation(
            offer.nachbuchbar()
                ? "auswertung.ausfall.nachbuchbar"
                : "auswertung.ausfall.not-nachbuchbar"));
    add(nachbuchen);

    Div warning = new Div();
    warning.addClassName("ausfall-dialog__warning");
    warning.setText(getTranslation("auswertung.ausfall.warning"));
    add(warning);

    render();

    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    confirm.addClickListener(
        _ -> {
          onConfirm.accept(selection.selectedTerminIds());
          close();
        });

    getFooter().add(abort, confirm);
  }

  private void render() {
    rows.removeAll();
    for (SlotRow slot : selection.slots()) {
      rows.add(createRow(slot));
    }
    summary.setText(
        getTranslation("auswertung.ausfall.summary.termine", selection.terminCount())
            + " · "
            + getTranslation("auswertung.ausfall.summary.empfaenger", selection.empfaengerCount()));
    confirm.setEnabled(selection.hasSelection());
  }

  private Div createRow(SlotRow slot) {
    Div row = new Div();
    row.addClassName("ausfall-dialog__row");

    Checkbox checkbox = new Checkbox(selection.isSelected(slot));
    checkbox.setEnabled(selection.isSelectable(slot));
    checkbox.addValueChangeListener(
        event -> {
          selection.toggle(slot);
          render();
        });

    Span time = new Span(Formats.time(slot.time()));
    time.addClassName("ausfall-dialog__time");

    Span state = new Span(stateText(slot));
    state.addClassName("ausfall-dialog__state");

    row.add(checkbox, time, state);
    return row;
  }

  private String stateText(SlotRow slot) {
    if (slot.state() == SlotState.ENTFALLEN) {
      return getTranslation("auswertung.ausfall.state.entfallen");
    }
    if (slot.state() == SlotState.VERGEBEN) {
      return getTranslation("auswertung.ausfall.state.vergeben") + " · " + slot.schuelerName();
    }
    return getTranslation("auswertung.ausfall.state.buchbar");
  }
}
