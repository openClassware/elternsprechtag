package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;

/** Outbound port: the version the application was built as. */
public interface Versions {

  Version current();
}
