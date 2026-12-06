package de.openclassware.elternsprechtag.layout;

import com.vaadin.flow.spring.security.AuthenticationContext;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.format.Formats;
import de.openclassware.elternsprechtag.layout.LegalLinks.LegalLink;
import de.openclassware.elternsprechtag.layout.VersionSource.Version;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class PageLayoutPresenter {

  private final ElternsprechtagProperties elternsprechtagProperties;
  private final AuthenticationContext authenticationContext;
  private final VersionSource versionSource;

  List<LegalLink> getLegalLinks() {
    return LegalLinks.of(
        elternsprechtagProperties.getImpressumUrl(),
        elternsprechtagProperties.getDatenschutzerklaerungUrl());
  }

  /**
   * The version line of the footer as i18n key with parameters — translated at the view. Empty
   * unless the Organizer is logged in: Eltern and the login page do not see the version.
   */
  Optional<VersionText> getVersionText() {
    if (!authenticationContext.isAuthenticated()) {
      return Optional.empty();
    }
    Version version = versionSource.current();
    if (version.development()) {
      return Optional.of(new VersionText("main.version.development"));
    }
    return Optional.of(
        new VersionText("main.version", version.revision(), Formats.dateShort(version.builtOn())));
  }

  record VersionText(String key, Object... parameters) {}
}
