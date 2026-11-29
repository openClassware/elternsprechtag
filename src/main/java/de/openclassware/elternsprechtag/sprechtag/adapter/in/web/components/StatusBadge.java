package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Span;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;

@CssImport("./styles/components/status-badge.css")
public class StatusBadge extends Span {

  public StatusBadge(SprechtagStatus status) {
    addClassName("status-badge");
    addClassName(modifier(status));

    Span dot = new Span();
    dot.addClassName("status-badge__dot");

    Span label = new Span(getTranslation(labelKey(status)));
    label.addClassName("status-badge__label");

    add(dot, label);
  }

  private String modifier(SprechtagStatus status) {
    return switch (status) {
      case ENTWURF -> "status-badge--entwurf";
      case VEROEFFENTLICHT -> "status-badge--veroeffentlicht";
      case ABGESAGT -> "status-badge--abgesagt";
      case ABGESCHLOSSEN -> "status-badge--abgeschlossen";
    };
  }

  private String labelKey(SprechtagStatus status) {
    return switch (status) {
      case ENTWURF -> "sprechtag.status.entwurf";
      case VEROEFFENTLICHT -> "sprechtag.status.veroeffentlicht";
      case ABGESAGT -> "sprechtag.status.abgesagt";
      case ABGESCHLOSSEN -> "sprechtag.status.abgeschlossen";
    };
  }
}
