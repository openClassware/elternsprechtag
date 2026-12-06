package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.OrganizerPresenter.OrganizerModel;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.Card;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.NextSprechtage;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.NoNextSprechtage;
import de.openclassware.elternsprechtag.layout.MainLayout;
import jakarta.annotation.security.RolesAllowed;

@Route(value = OrganizerView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/organizer-view.css")
public class OrganizerView extends Div {

  public static final String ROUTE = "organizers";

  /** First page of the Stammdatenpflege (Schulorganisation) — by path, see {@link #stammdatenCard}. */
  public static final String STAMMDATEN_ROUTE = "stammdaten/klassen";

  OrganizerView(OrganizerPresenter presenter) {
    addClassName("organizer-view");
    OrganizerModel model = presenter.load();
    add(
        createGreeting(model.username()),
        createIntro(),
        createCards(),
        createNextSprechtageHeading(),
        createUpcoming(model));
  }

  private Component createUpcoming(OrganizerModel model) {
    return model.hasUpcoming()
        ? new NextSprechtage(model.upcoming())
        : new NoNextSprechtage();
  }

  private Component createNextSprechtageHeading() {
    H2 heading = new H2(getTranslation("organizer.next-heading"));
    heading.addClassName("organizer-view__next-sprechtage-heading");
    return heading;
  }

  private Component createCards() {
    Div cards = new Div();
    cards.addClassName("organizer-view__cards");
    cards.add(createElternsprechtagCard(), manageElternsprechtagCard(), stammdatenCard());
    return cards;
  }

  /**
   * The Stammdatenpflege belongs to the Schulorganisation, which this context must not import — the
   * route is therefore a path, not a view class. A test keeps it in step with the page it leads to.
   */
  private Card stammdatenCard() {
    Card card =
        new Card(
            VaadinIcon.ACADEMY_CAP,
            getTranslation("organizer.card.stammdaten.title"),
            getTranslation("organizer.card.stammdaten.description"));
    card.addClickListener(_ -> card.getUI().ifPresent(ui -> ui.navigate(STAMMDATEN_ROUTE)));
    return card;
  }

  private Card createElternsprechtagCard() {
    Card card =
        new Card(
            VaadinIcon.PLUS,
            getTranslation("organizer.card.new.title"),
            getTranslation("organizer.card.new.description"));
    card.primary();
    card.addClickListener(_ -> card.getUI().ifPresent(this::navigateToEditSprechtag));
    return card;
  }

  private void navigateToEditSprechtag(UI ui) {
    ui.navigate(EditSprechtagView.ROUTE);
  }

  private Card manageElternsprechtagCard() {
    Card card =
        new Card(
            VaadinIcon.LIST,
            getTranslation("organizer.card.manage.title"),
            getTranslation("organizer.card.manage.description"));
    card.addClickListener(_ -> card.getUI().ifPresent(this::navigateToManageSprechtag));
    return card;
  }

  private void navigateToManageSprechtag(UI ui) {
    ui.navigate(ManageSprechtagView.ROUTE);
  }

  private Div createGreeting(String username) {
    Div greeting = new Div();
    greeting.addClassName("organizer-view__greeting");
    greeting.setText(getTranslation("organizer.greeting", username));
    return greeting;
  }

  private Div createIntro() {
    Div intro = new Div();
    intro.addClassName("organizer-view__intro");
    intro.setText(getTranslation("organizer.intro"));
    return intro;
  }
}
