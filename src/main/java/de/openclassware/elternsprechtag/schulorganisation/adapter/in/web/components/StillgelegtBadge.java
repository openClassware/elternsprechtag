package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components;

import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Span;

/** Status of a Stammdatum in a maintenance list: aktiv or stillgelegt. */
@CssImport("./styles/components/stillgelegt-badge.css")
public class StillgelegtBadge extends Span {

  public StillgelegtBadge(boolean stillgelegt) {
    addClassName("stillgelegt-badge");
    addClassName(stillgelegt ? "stillgelegt-badge--stillgelegt" : "stillgelegt-badge--aktiv");

    Span dot = new Span();
    dot.addClassName("stillgelegt-badge__dot");

    Span label =
        new Span(
            getTranslation(stillgelegt ? "stammdaten.status.stillgelegt" : "stammdaten.status.aktiv"));
    label.addClassName("stillgelegt-badge__label");

    add(dot, label);
  }
}
