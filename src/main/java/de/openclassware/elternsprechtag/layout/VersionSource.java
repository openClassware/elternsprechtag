package de.openclassware.elternsprechtag.layout;

import java.time.LocalDate;

/**
 * What the footer needs to know about the running version. The layout stands outside both contexts,
 * so it declares this seam itself; {@code config} wires it to the use case that knows the version.
 */
public interface VersionSource {

  Version current();

  /** Either a development build (no revision, no date) or an official build (both set). */
  record Version(boolean development, String revision, LocalDate builtOn) {}
}
