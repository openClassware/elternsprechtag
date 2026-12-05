package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.InstalledVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Passes the installed version through to the outbound port. */
@Service
@RequiredArgsConstructor
class ViewVersionService implements ViewVersion {

  private final InstalledVersion installedVersion;

  @Override
  public Version current() {
    return installedVersion.current();
  }
}
