package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import java.util.Comparator;
import java.util.List;

@CssImport("./styles/components/next-sprechtage.css")
public class NextSprechtage extends Div {

  public NextSprechtage(List<SprechtagRow> sprechtage) {
    addClassName("next-sprechtage");
    sprechtage.stream()
        .sorted(Comparator.comparing(SprechtagRow::date).reversed())
        .map(SprechtagCard::new)
        .forEach(this::add);
  }
}
