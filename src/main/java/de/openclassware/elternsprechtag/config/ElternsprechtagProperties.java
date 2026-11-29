package de.openclassware.elternsprechtag.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties("elternsprechtag")
public class ElternsprechtagProperties {

    public String schoolname;

    /**
     * Stellvertreteradresse for Familien without an email address of their own — only relevant for
     * the Nachtragen. Deliberately without a sample default in {@code application.properties}:
     * otherwise real Absagen would go to this address as soon as somebody runs the instance
     * unconfigured. {@code null}/empty means "not configured" — then the Nachtragen view does not
     * offer the toggle in the first place.
     */
    public String stellvertreteradresse;

    /**
     * Address of the imprint of the school or of the body maintaining it — optional (Issue #230).
     * If set, the footer of every web view links to it; {@code null}/empty omits the link.
     */
    public String impressumUrl;

    /** Address of the privacy policy — optional like {@link #impressumUrl}. */
    public String datenschutzerklaerungUrl;

}
