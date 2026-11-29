package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.LegalLinks.LegalLink;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class PageLayoutPresenter {

  private final ElternsprechtagProperties elternsprechtagProperties;

  List<LegalLink> getLegalLinks() {
    return LegalLinks.of(
        elternsprechtagProperties.getImpressumUrl(),
        elternsprechtagProperties.getDatenschutzerklaerungUrl());
  }
}
