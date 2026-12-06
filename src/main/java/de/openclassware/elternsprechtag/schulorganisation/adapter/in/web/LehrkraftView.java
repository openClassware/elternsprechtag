package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.layout.Breadcrumb;
import de.openclassware.elternsprechtag.layout.MainLayout;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.StammdatenMessages.Message;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Refusal;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.StillgelegtBadge;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.security.Roles;
import jakarta.annotation.security.RolesAllowed;
import java.util.Optional;
import java.util.UUID;

/**
 * The page of one Lehrkraft: name and Kürzel, changeable. The Lehraufträge of the Lehrkraft will
 * be shown here by a later ticket. A stillgelegte Lehrkraft can be opened as well — to be
 * reaktiviert, not to be changed.
 */
@Route(value = LehrkraftView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/stammdaten-view.css")
public class LehrkraftView extends Div implements HasUrlParameter<String> {

  public static final String ROUTE = "stammdaten/lehrkraft";

  private final LehrkraeftePresenter presenter;
  private final Div content = new Div();

  private UUID id;

  LehrkraftView(LehrkraeftePresenter presenter) {
    this.presenter = presenter;
    addClassName("stammdaten-view");
    content.addClassName("stammdaten-view__detail");
    add(content);
  }

  @Override
  public void setParameter(BeforeEvent event, String lehrkraftId) {
    Optional<UUID> parsed = parseId(lehrkraftId);
    if (parsed.isEmpty() || presenter.find(parsed.get()).isEmpty()) {
      event.rerouteToError(NotFoundException.class, "Lehrkraft not found: " + lehrkraftId);
      return;
    }
    id = parsed.get();
    render();
  }

  private void render() {
    LehrkraftItem lehrkraft = presenter.find(id).orElseThrow();
    String name = LehrkraeftePresenter.displayName(lehrkraft);

    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("stammdaten-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), KlassenView.OVERVIEW_ROUTE);
    breadcrumb.addLink(getTranslation("stammdaten.lehrkraefte.breadcrumb"), LehrkraefteView.ROUTE);
    breadcrumb.addCurrent(name);

    Div header = new Div(new H2(name), new StillgelegtBadge(lehrkraft.stillgelegt()));
    header.addClassName("stammdaten-view__header");

    Div facts = new Div();
    facts.addClassName("stammdaten-view__facts");
    facts.add(
        fact("stammdaten.lehrkraefte.field.first-name", lehrkraft.firstName()),
        fact("stammdaten.lehrkraefte.field.last-name", lehrkraft.lastName()),
        fact("stammdaten.lehrkraefte.field.kuerzel", lehrkraft.kuerzel()));

    Button action;
    if (lehrkraft.stillgelegt()) {
      action = new Button(getTranslation("stammdaten.action.reaktivieren"));
      action.setIcon(VaadinIcon.ARROW_BACKWARD.create());
      action.addClickListener(
          _ -> {
            StammdatenMessages.show(this, presenter.reaktivieren(lehrkraft));
            render();
          });
    } else {
      action = new Button(getTranslation("stammdaten.action.change"));
      action.setIcon(VaadinIcon.EDIT.create());
      action.addClickListener(_ -> openChangeDialog(lehrkraft));
    }
    action.addThemeVariants(ButtonVariant.PRIMARY);
    Div actions = new Div(action);
    actions.addClassName("stammdaten-view__detail-actions");

    content.removeAll();
    content.add(breadcrumb, header, facts, actions);
  }

  private Div fact(String labelKey, String value) {
    Span label = new Span(getTranslation(labelKey));
    label.addClassName("stammdaten-view__fact-label");
    Span text = new Span(value);
    text.addClassName("stammdaten-view__fact-value");
    Div fact = new Div(label, text);
    fact.addClassName("stammdaten-view__fact");
    return fact;
  }

  private void openChangeDialog(LehrkraftItem lehrkraft) {
    LehrkraftDialogs.change(
            this,
            lehrkraft,
            input -> {
              Message message =
                  presenter.change(
                      lehrkraft.id(), input.firstName(), input.lastName(), input.kuerzel());
              if (message.error()) {
                return new Refusal(message.text(this), message.key().endsWith("kuerzel"));
              }
              StammdatenMessages.show(this, message);
              render();
              return null;
            })
        .open();
  }

  private static Optional<UUID> parseId(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
