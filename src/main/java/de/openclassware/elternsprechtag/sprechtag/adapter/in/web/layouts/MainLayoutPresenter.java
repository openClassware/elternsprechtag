package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import com.vaadin.flow.spring.security.AuthenticationContext;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class MainLayoutPresenter {

  private final AuthenticationContext authenticationContext;
  private final ElternsprechtagProperties elternsprechtagProperties;
  private final ViewVersion viewVersion;

  String getUsername() {
    return authenticationContext.getPrincipalName().orElse("?");
  }

  String getAvatar() {
    return authenticationContext
            .getPrincipalName()
            .map(name -> name.substring(0, 1))
            .map(String::toUpperCase)
            .orElse("?");
  }

  String getSchoolname() {
    return elternsprechtagProperties.getSchoolname();
  }

  /** Translation key and parameters of the footer text; the view only translates and shows it. */
  record VersionText(String key, Object[] params) {}

  VersionText getVersionText() {
    Version version = viewVersion.current();
    if (version.development()) {
      return new VersionText("main.version.development", new Object[0]);
    }
    return new VersionText(
        "main.version", new Object[] {version.revision(), Formats.dateShort(version.builtOn())});
  }

  void logout() {
    authenticationContext.logout();
  }
}
