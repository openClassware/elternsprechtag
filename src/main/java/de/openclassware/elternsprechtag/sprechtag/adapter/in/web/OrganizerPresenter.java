package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import com.vaadin.flow.spring.security.AuthenticationContext;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class OrganizerPresenter {

  private static final Set<SprechtagStatus> UPCOMING_STATUS =
      EnumSet.of(SprechtagStatus.VEROEFFENTLICHT, SprechtagStatus.ENTWURF);

  private final AuthenticationContext authenticationContext;
  private final ViewSprechtagOverview viewSprechtagOverview;

  /**
   * View model of the Organizer overview: everything the view needs for rendering — without logic
   * in the view.
   */
  record OrganizerModel(String username, List<SprechtagRow> upcoming) {
    boolean hasUpcoming() {
      return !upcoming.isEmpty();
    }
  }

  OrganizerModel load() {
    return new OrganizerModel(username(), upcomingSprechtage());
  }

  private String username() {
    return authenticationContext.getPrincipalName().orElse("?");
  }

  private List<SprechtagRow> upcomingSprechtage() {
    return viewSprechtagOverview.all().stream()
        .filter(sprechtag -> UPCOMING_STATUS.contains(sprechtag.status()))
        .toList();
  }
}
