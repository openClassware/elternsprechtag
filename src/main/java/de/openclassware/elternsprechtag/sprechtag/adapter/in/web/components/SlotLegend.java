package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

/** Legende der Slot-Farben (frei/belegt) neben der Schrittüberschrift des Terminschritts. */
public class SlotLegend extends Div {

  public SlotLegend() {
    addClassName("elternsprechtag-view__legend");
    add(
        item("buchbar", "elternsprechtag.termin.legend.buchbar"),
        item("not-buchbar", "elternsprechtag.termin.legend.not-buchbar"));
  }

  private Div item(String modifier, String translationKey) {
    Div item = new Div();
    item.addClassName("elternsprechtag-view__legend-item");
    Span swatch = new Span();
    swatch.addClassName("elternsprechtag-view__legend-swatch");
    swatch.addClassName("elternsprechtag-view__legend-swatch--" + modifier);
    item.add(swatch, new Span(getTranslation(translationKey)));
    return item;
  }
}
