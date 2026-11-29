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
 * keinen freien Termin ({@code nichtsFrei}), tritt die Karte zurück und sagt es als Pille in
 * Worten — die Dämpfung allein wäre nur Farbe. Klickbar bleibt sie, damit der Hinweis im Raster
 * erreichbar ist.
 */
public class LehrkraftKarte extends Div {

  public LehrkraftKarte(
      LehrkraftOption lehrkraft,
      boolean selected,
      boolean nichtsFrei,
      SlotOption gewaehlterSlot,
      Runnable onClick) {
    addClassName("elternsprechtag-view__lehrkraft");
    if (selected) {
      addClassName("elternsprechtag-view__lehrkraft--selected");
    }
    if (nichtsFrei) {
      addClassName("elternsprechtag-view__lehrkraft--nichts-frei");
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

    if (gewaehlterSlot != null) {
      Span pill = new Span();
      pill.addClassName("elternsprechtag-view__lehrkraft-pill");
      pill.add(VaadinIcon.CHECK.create(), new Span(Formats.time(gewaehlterSlot.time())));
      add(pill);
    } else if (nichtsFrei) {
      Span pill = new Span(getTranslation("elternsprechtag.lehrkraft.nichts-frei"));
      pill.addClassName("elternsprechtag-view__lehrkraft-pill");
      pill.addClassName("elternsprechtag-view__lehrkraft-pill--nichts-frei");
      add(pill);
    }

    addClickListener(event -> onClick.run());
  }
}
