package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;

/**
 * Shows the Zugangs-Link of a Sprechtag for passing on to the Eltern and puts it into the clipboard
 * on demand. The link stands as text in a {@link Div} and not in a read-only text field: an {@code
 * input} never wraps and cut the link off — the measurement is in the stylesheet. Stays a pure
 * display component.
 */
@CssImport("./styles/components/share-link-dialog.css")
public class ShareLinkDialog extends Dialog {

  public ShareLinkDialog(String link) {
    setHeaderTitle(getTranslation("manage-sprechtag.share.title"));

    Div linkText = new Div();
    linkText.addClassName("share-link-dialog__link");
    linkText.setText(link);
    add(linkText);

    Button close = new Button(getTranslation("manage-sprechtag.share.close"), _ -> close());
    close.addThemeVariants(ButtonVariant.TERTIARY);

    Button copy = new Button(getTranslation("manage-sprechtag.share.copy"), VaadinIcon.COPY.create());
    copy.addThemeVariants(ButtonVariant.PRIMARY);
    copy.addClickListener(
        _ -> {
          getUI().ifPresent(ui -> ui.getPage().executeJs("navigator.clipboard.writeText($0)", link));
          Notification.show(getTranslation("manage-sprechtag.share.copied"));
        });

    getFooter().add(close, copy);
  }
}
