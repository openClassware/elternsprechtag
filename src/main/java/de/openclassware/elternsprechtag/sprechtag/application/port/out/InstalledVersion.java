package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;

/** Outbound port: where the running application learns which build it is. */
public interface InstalledVersion {

  Version current();
}
