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
 * Terminraster der aufgeklappten Lehrkraft samt Notizfeld; sitzt in der Liste direkt hinter ihrer
 * Karte. Der Zustand je Slot (frei/belegt/gewählt/Konflikt) und die Verfügbarkeit der Lehrkraft
 * kommen vom Aufrufer — der Warenkorb, der sie kennt, bleibt Vaadin-frei und darf hier nicht
 * importiert werden. Ohne freien Termin steht statt Raster und Notizfeld nur ein Hinweis.
 */
public class TerminGrid extends Div {

  /** Zustand eines Slots aus Sicht der aktuellen Auswahl. */
  public enum SlotState {
    BUCHBAR,
    NOT_BUCHBAR,
    SELECTED,
    ZEITKONFLIKT
  }

  /** Was die Lehrkraft überhaupt noch anbietet, unabhängig von der Auswahl. */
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
