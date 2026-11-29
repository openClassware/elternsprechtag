package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Termin grid of the opened Lehrkraft together with the Notiz field; sits in the list directly
 * behind its card. The state per Slot (buchbar/not buchbar/selected/Zeitkonflikt) and the
 * availability of the Lehrkraft come from the caller — the cart that knows them stays Vaadin-free
 * and must not be imported here. Without a buchbarer Termin there is only a notice instead of grid
 * and Notiz field.
 */
public class TerminGrid extends Div {

  /** State of a Slot from the point of view of the current selection. */
  public enum SlotState {
    BUCHBAR,
    NOT_BUCHBAR,
    SELECTED,
    ZEITKONFLIKT
  }

  /** What the Lehrkraft still offers at all, independent of the selection. */
  public enum Availability {
    BUCHBAR,
    NONE_BUCHBAR,
    NO_TERMINE
  }

  public TerminGrid(
      List<SlotOption> slots,
      Availability availability,
      Function<SlotOption, SlotState> stateOf,
      Consumer<SlotOption> onSelect,
      Runnable onDeselect,
      String notiz,
      boolean notizEnabled,
      Consumer<String> onNotizChange) {
    addClassName("elternsprechtag-view__slot-panel");

    switch (availability) {
      case NO_TERMINE -> add(placeholder("elternsprechtag.termin.empty"));
      case NONE_BUCHBAR -> add(placeholder("elternsprechtag.termin.none-buchbar"));
      case BUCHBAR -> {
        Div grid = new Div();
        grid.addClassName("elternsprechtag-view__slot-grid");
        slots.forEach(
            slot -> grid.add(createSlot(slot, stateOf.apply(slot), onSelect, onDeselect)));
        add(grid, new NotizField(notiz, notizEnabled, onNotizChange));
      }
    }
  }

  private Component placeholder(String translationKey) {
    Div placeholder = new Div();
    placeholder.addClassName("elternsprechtag-view__placeholder");
    placeholder.setText(getTranslation(translationKey));
    return placeholder;
  }

  private Component createSlot(
      SlotOption slot, SlotState state, Consumer<SlotOption> onSelect, Runnable onDeselect) {
    Div slotEl = new Div();
    slotEl.addClassName("elternsprechtag-view__slot");
    slotEl.add(new Span(Formats.time(slot.time())));

    switch (state) {
      case NOT_BUCHBAR -> slotEl.addClassName("elternsprechtag-view__slot--not-buchbar");
      case ZEITKONFLIKT -> slotEl.addClassName("elternsprechtag-view__slot--zeitkonflikt");
      case SELECTED -> {
        slotEl.addClassName("elternsprechtag-view__slot--selected");
        Span check = new Span();
        check.addClassName("elternsprechtag-view__slot-check");
        check.add(VaadinIcon.CHECK.create());
        slotEl.add(check);
        slotEl.addClickListener(event -> onDeselect.run());
      }
      case BUCHBAR -> slotEl.addClickListener(event -> onSelect.accept(slot));
    }
    return slotEl;
  }
}
