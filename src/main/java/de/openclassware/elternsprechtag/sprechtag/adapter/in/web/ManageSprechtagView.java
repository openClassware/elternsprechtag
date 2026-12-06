package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.security.Roles;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.Breadcrumb;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SprechtagAbsagenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SprechtagLoeschenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.ShareLinkDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SprechtagFilterBar;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.SprechtagTable;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components.TermineErgaenzenDialog;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import jakarta.annotation.security.RolesAllowed;
import java.util.List;
import java.util.UUID;

@Route(value = ManageSprechtagView.ROUTE, layout = MainLayout.class)
@RolesAllowed(Roles.ORGANIZER)
@CssImport("./styles/manage-sprechtag-view.css")
public class ManageSprechtagView extends Div {

  public static final String ROUTE = "sprechtage";

  private final ManageSprechtagPresenter presenter;
  private final SprechtagTable table;
  private final TextField search;
  private final Div filterRow;

  private List<SprechtagRow> sprechtage;
  private SprechtagFilterBar filterBar;
  private SprechtagStatus statusFilter;

  ManageSprechtagView(ManageSprechtagPresenter presenter) {
    this.presenter = presenter;
    this.sprechtage = presenter.findAllSprechtage();
    addClassName("manage-sprechtag-view");
    this.table =
        new SprechtagTable(
            sprechtage, this::onStatusChange, this::onDuplicate, this::onShare,
            this::onLoeschen,
            sprechtag -> presenter.lehrkraefteWithoutTermine(sprechtag.id(), sprechtag.status()),
            this::onTermineErgaenzen);
    this.search = createSearch();
    this.filterBar = new SprechtagFilterBar(sprechtage, statusFilter, this::onStatusSelected);
    this.filterRow = createFilterRow();
    add(createBreadcrumb(), createHeader(), filterRow, table);
  }

  private Breadcrumb createBreadcrumb() {
    Breadcrumb breadcrumb = new Breadcrumb();
    breadcrumb.addClassName("manage-sprechtag-view__breadcrumb");
    breadcrumb.addLink(getTranslation("breadcrumb.overview"), OrganizerView.class);
    breadcrumb.addCurrent(getTranslation("manage-sprechtag.header.title"));
    return breadcrumb;
  }

  private Div createHeader() {
    Div header = new Div();
    header.addClassName("manage-sprechtag-view__header");
    header.add(new H2(getTranslation("manage-sprechtag.header.title")), createNewButton());
    return header;
  }

  private Button createNewButton() {
    Button newButton = new Button(getTranslation("manage-sprechtag.new-button"));
    newButton.addClassName("manage-sprechtag-view__new-button");
    newButton.setIcon(VaadinIcon.PLUS.create());
    newButton.addThemeVariants(ButtonVariant.PRIMARY);
    newButton.addClickListener(_ -> getUI().ifPresent(ui -> ui.navigate(EditSprechtagView.ROUTE)));
    return newButton;
  }

  private Div createFilterRow() {
    Div row = new Div();
    row.addClassName("manage-sprechtag-view__filter-row");
    row.add(filterBar, search);
    return row;
  }

  private TextField createSearch() {
    TextField field = new TextField();
    field.addClassName("manage-sprechtag-view__search");
    field.setPlaceholder(getTranslation("manage-sprechtag.search.placeholder"));
    field.setPrefixComponent(VaadinIcon.SEARCH.create());
    field.setClearButtonVisible(true);
    field.setValueChangeMode(ValueChangeMode.EAGER);
    field.addValueChangeListener(event -> applyFilters());
    return field;
  }

  private void onStatusSelected(SprechtagStatus status) {
    this.statusFilter = status;
    applyFilters();
  }

  private void onStatusChange(SprechtagRow sprechtag, SprechtagStatus newStatus) {
    if (newStatus == SprechtagStatus.ABGESAGT) {
      long affectedEmpfaenger = presenter.countAffectedEmpfaenger(sprechtag.id());
      new SprechtagAbsagenDialog(
              sprechtag.title(), affectedEmpfaenger, () -> applyStatusChange(sprechtag, newStatus))
          .open();
      return;
    }
    applyStatusChange(sprechtag, newStatus);
  }

  private void applyStatusChange(SprechtagRow sprechtag, SprechtagStatus newStatus) {
    presenter
        .changeStatus(sprechtag.id(), newStatus)
        .forEach(message -> SprechtagMessages.show(this, message));
    reload();
  }

  private void onDuplicate(SprechtagRow sprechtag) {
    UUID copyId = presenter.duplicate(sprechtag.id());
    getUI().ifPresent(ui -> ui.navigate(EditSprechtagView.ROUTE + "/" + copyId));
  }

  private void onLoeschen(SprechtagRow sprechtag) {
    new SprechtagLoeschenDialog(sprechtag.title(), () -> applyLoeschen(sprechtag)).open();
  }

  private void applyLoeschen(SprechtagRow sprechtag) {
    presenter.loeschen(sprechtag.id()).forEach(message -> SprechtagMessages.show(this, message));
    reload();
  }

  private void onTermineErgaenzen(SprechtagRow sprechtag) {
    List<String> names = presenter.lehrkraefteWithoutTermine(sprechtag.id(), sprechtag.status());
    new TermineErgaenzenDialog(sprechtag.title(), names, () -> applyTermineErgaenzen(sprechtag))
        .open();
  }

  private void applyTermineErgaenzen(SprechtagRow sprechtag) {
    int created = presenter.supplementTermine(sprechtag.id());
    Notification.show(getTranslation("manage-sprechtag.termine-ergaenzen.done", created));
    reload();
  }

  private void onShare(SprechtagRow sprechtag) {
    new ShareLinkDialog(presenter.zugangsLink(sprechtag.accessToken())).open();
  }

  private void reload() {
    this.sprechtage = presenter.findAllSprechtage();
    SprechtagFilterBar newFilterBar =
        new SprechtagFilterBar(sprechtage, statusFilter, this::onStatusSelected);
    filterRow.replace(filterBar, newFilterBar);
    filterBar = newFilterBar;
    applyFilters();
  }

  private void applyFilters() {
    table.setSprechtage(presenter.filter(sprechtage, statusFilter, search.getValue()));
  }
}
