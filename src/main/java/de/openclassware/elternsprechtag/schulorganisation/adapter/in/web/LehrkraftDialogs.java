package de.openclassware.elternsprechtag.schulorganisation.adapter.in.web;

import com.vaadin.flow.component.Component;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Input;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Labels;
import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.components.LehrkraftDialog.Save;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;

/** The two ways into the {@link LehrkraftDialog}, shared by the list and the Lehrkraft page. */
final class LehrkraftDialogs {

  private LehrkraftDialogs() {}

  static LehrkraftDialog create(Component source, Save onSave) {
    return new LehrkraftDialog(
        labels(source, source.getTranslation("stammdaten.lehrkraefte.create"), "create"),
        new Input("", "", ""),
        onSave);
  }

  static LehrkraftDialog change(Component source, LehrkraftItem lehrkraft, Save onSave) {
    String title =
        source.getTranslation(
            "stammdaten.lehrkraefte.change.title", LehrkraeftePresenter.displayName(lehrkraft));
    return new LehrkraftDialog(
        labels(source, title, "change"),
        new Input(lehrkraft.firstName(), lehrkraft.lastName(), lehrkraft.kuerzel()),
        onSave);
  }

  private static Labels labels(Component source, String title, String action) {
    return new Labels(
        title,
        source.getTranslation("stammdaten.lehrkraefte.field.first-name"),
        source.getTranslation("stammdaten.lehrkraefte.field.last-name"),
        source.getTranslation("stammdaten.lehrkraefte.field.kuerzel"),
        source.getTranslation("stammdaten.lehrkraefte." + action + ".confirm"));
  }
}
