package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Footer;
import com.vaadin.flow.router.RouterLayout;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.LegalLinks.LegalLink;
import java.util.List;

/**
 * Outermost frame of every web view (Issue #230): content on top, below it the footer with the
 * links to imprint and privacy policy. {@link MainLayout} hooks itself in as a child, login and
 * Eltern Buchung directly — so every view carries the same footer. Without a configured address the
 * footer is left out altogether.
 *
 * <p>{@code @AnonymousAllowed}, because Vaadin checks the access at every parent layout, too: the
 * Eltern reach their page anonymously.
 */
@AnonymousAllowed
@CssImport("./styles/layouts/page-layout.css")
public class PageLayout extends Div implements RouterLayout {

  private final Div content = new Div();

  PageLayout(PageLayoutPresenter presenter) {
    addClassName("page-layout");
    content.addClassName("page-layout__content");
    add(content);

    List<LegalLink> links = presenter.getLegalLinks();
    if (!links.isEmpty()) {
      add(footer(links));
    }
  }

  @Override
  public void showRouterLayoutContent(HasElement routerLayoutContent) {
    content.getElement().removeAllChildren();
    if (routerLayoutContent != null) {
      content.getElement().appendChild(routerLayoutContent.getElement());
    }
  }

  private Footer footer(List<LegalLink> links) {
    Footer footer = new Footer();
    footer.addClassName("page-layout__footer");
    for (LegalLink link : links) {
      Anchor anchor = new Anchor(link.url(), getTranslation(link.textKey()));
      anchor.setTarget(AnchorTarget.BLANK);
      anchor.getElement().setAttribute("rel", "noopener");
      anchor.addClassName("page-layout__link");
      footer.add(anchor);
    }
    return footer;
  }
}
