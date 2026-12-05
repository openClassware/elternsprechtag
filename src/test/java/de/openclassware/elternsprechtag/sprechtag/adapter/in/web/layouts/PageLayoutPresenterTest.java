package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.vaadin.flow.spring.security.AuthenticationContext;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Who sees the version line in the footer — without Spring, without Vaadin. */
class PageLayoutPresenterTest {

  private final AuthenticationContext authentication = mock(AuthenticationContext.class);
  private final ViewVersion viewVersion = mock(ViewVersion.class);

  private PageLayoutPresenter presenter() {
    return new PageLayoutPresenter(new ElternsprechtagProperties(), authentication, viewVersion);
  }

  @Test
  void anonymous_seesNoVersion() {
    when(authentication.isAuthenticated()).thenReturn(false);
    when(viewVersion.current()).thenReturn(new Version(false, "a1b2c3d", LocalDate.of(2026, 12, 5)));

    assertThat(presenter().getVersionText()).isEmpty();
  }

  @Test
  void organizer_seesRevisionAndBuildDate() {
    when(authentication.isAuthenticated()).thenReturn(true);
    when(viewVersion.current()).thenReturn(new Version(false, "a1b2c3d", LocalDate.of(2026, 12, 5)));

    var text = presenter().getVersionText().orElseThrow();

    assertThat(text.key()).isEqualTo("main.version");
    assertThat(text.parameters()).containsExactly("a1b2c3d", "05.12.2026");
  }

  @Test
  void organizer_onDevelopmentBuild_seesDevelopmentText() {
    when(authentication.isAuthenticated()).thenReturn(true);
    when(viewVersion.current()).thenReturn(new Version(true, null, null));

    var text = presenter().getVersionText().orElseThrow();

    assertThat(text.key()).isEqualTo("main.version.development");
  }

  @Test
  void organizerWithoutLegalLinks_hasVersionButNoLinks() {
    when(authentication.isAuthenticated()).thenReturn(true);
    when(viewVersion.current()).thenReturn(new Version(true, null, null));

    assertThat(presenter().getLegalLinks()).isEmpty();
    assertThat(presenter().getVersionText()).isPresent();
  }
}
