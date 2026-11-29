package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;

/**
 * Karte einer Lehrkraft in der Buchungsliste: Kürzel, Name, Fächer und, sofern schon gewählt, ihr
 * Termin als Pille. Ein Klick auf die Karte klappt sie auf ({@code onClick}); ob sie aufgeklappt
 * oder bereits gewählt ist, entscheidet der Aufrufer über {@code selected}. Hat die Lehrkraft
 * keinen freien Termin ({@code noneBuchbar}), tritt die Karte zurück und sagt es als Pille in
 * Worten — die Dämpfung allein wäre nur Farbe. Klickbar bleibt sie, damit der Hinweis im Raster
 * erreichbar ist.
 */
public class LehrkraftCard extends Div {

  public LehrkraftCard(
      LehrkraftOption lehrkraft,
      boolean selected,
      boolean noneBuchbar,
      SlotOption selectedSlot,
      Runnable onClick) {
    addClassName("elternsprechtag-view__lehrkraft");
    if (selected) {
      addClassName("elternsprechtag-view__lehrkraft--selected");
    }
    if (noneBuchbar) {
      addClassName("elternsprechtag-view__lehrkraft--none-buchbar");
    }

    Span badge = new Span(lehrkraft.kuerzel());
    badge.addClassName("elternsprechtag-view__lehrkraft-badge");

    Div info = new Div();
    info.addClassName("elternsprechtag-view__lehrkraft-info");
    Div name = new Div();
    name.addClassName("elternsprechtag-view__lehrkraft-name");
    name.setText(lehrkraft.lehrkraftName());
    Div faecher = new Div();
    faecher.addClassName("elternsprechtag-view__lehrkraft-faecher");
    faecher.setText(String.join(", ", lehrkraft.faecher()));
    info.add(name, faecher);

    add(badge, info);

    if (selectedSlot != null) {
      Span pill = new Span();
      pill.addClassName("elternsprechtag-view__lehrkraft-pill");
      pill.add(VaadinIcon.CHECK.create(), new Span(Formats.time(selectedSlot.time())));
      add(pill);
    } else if (noneBuchbar) {
      Span pill = new Span(getTranslation("elternsprechtag.lehrkraft.none-buchbar"));
      pill.addClassName("elternsprechtag-view__lehrkraft-pill");
      pill.addClassName("elternsprechtag-view__lehrkraft-pill--none-buchbar");
      add(pill);
    }

    addClickListener(event -> onClick.run());
  }
}
