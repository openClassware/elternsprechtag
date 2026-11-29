package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.EditSprechtagView;

@CssImport("./styles/components/no-next-sprechtage.css")
public class NoNextSprechtage extends Div {

  public NoNextSprechtage() {
    addClassName("no-next-sprechtage");
    add(createIcon(), createTitle(), createDescription(), createButton());
  }

  private Button createButton() {
    Button button = new Button();
    button.setIcon(VaadinIcon.PLUS.create());
    button.setText(getTranslation("no-next.button"));
    button.setThemeVariants(ButtonVariant.PRIMARY);
    button.addClickListener(_ -> button.getUI().ifPresent(this::navigateToEditSprechtag));
    return button;
  }

  private void navigateToEditSprechtag(UI ui) {
    ui.navigate(EditSprechtagView.ROUTE);
  }

  private Div createDescription() {
    Div description = new Div();
    description.setText(getTranslation("no-next.description"));
    description.addClassName("no-next-sprechtage__description");
    return description;
  }

  private Div createTitle() {
    Div title = new Div();
    title.setText(getTranslation("no-next.title"));
    title.addClassName("no-next-sprechtage__title");
    return title;
  }

  private Icon createIcon() {
    Icon icon = new Icon();
    icon.setIcon(VaadinIcon.CALENDAR);
    icon.addClassName("no-next-sprechtage__icon");
    return icon;
  }
}
