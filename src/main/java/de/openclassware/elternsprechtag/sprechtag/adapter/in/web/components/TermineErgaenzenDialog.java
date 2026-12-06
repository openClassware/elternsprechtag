package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import java.util.List;

/**
 * Confirmation dialog before Termine ergänzen: tells the Organizer for whom the Slots are created.
 * Pure display — what is missing is decided again by the use case at the click.
 */
@CssImport("./styles/components/termine-ergaenzen-dialog.css")
public class TermineErgaenzenDialog extends Dialog {

  public TermineErgaenzenDialog(String title, List<String> names, Runnable onConfirm) {
    setHeaderTitle(getTranslation("manage-sprechtag.termine-ergaenzen.title"));
    addClassName("termine-ergaenzen-dialog");

    Div message = new Div();
    message.addClassName("termine-ergaenzen-dialog__message");
    message.setText(getTranslation("manage-sprechtag.termine-ergaenzen.message", title));
    UnorderedList list = new UnorderedList();
    list.addClassName("termine-ergaenzen-dialog__names");
    names.forEach(name -> list.add(new ListItem(name)));
    message.add(list);
    add(message);

    Button abort =
        new Button(getTranslation("manage-sprechtag.termine-ergaenzen.abort"), _ -> close());
    abort.addThemeVariants(ButtonVariant.TERTIARY);
    Button confirm =
        new Button(
            getTranslation("manage-sprechtag.termine-ergaenzen.confirm"),
            _ -> {
              onConfirm.run();
              close();
            });
    confirm.addThemeVariants(ButtonVariant.PRIMARY);
    getFooter().add(abort, confirm);
  }
}
