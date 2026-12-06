package de.openclassware.elternsprechtag.layout;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.schulorganisation.adapter.in.web.KlassenView;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.OrganizerView;
import org.junit.jupiter.api.Test;

/**
 * The two web adapters link to each other by path, not by class — neither context may import the
 * other. This test is the only place that knows both and keeps the paths in step.
 */
class NavigationRoutesTest {

  @Test
  void organizerOverviewLeadsToTheFirstStammdatenPage() {
    assertThat(OrganizerView.STAMMDATEN_ROUTE).isEqualTo(KlassenView.ROUTE);
  }

  @Test
  void stammdatenPagesLeadBackToTheOrganizerOverview() {
    assertThat(KlassenView.OVERVIEW_ROUTE).isEqualTo(OrganizerView.ROUTE);
  }
}
