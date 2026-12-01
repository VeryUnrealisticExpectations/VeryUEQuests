package dev.veryue.vuequests.models.criteria;

import java.net.URI;

public record ComponentFieldDocumentation(String label, URI url) {
    public ComponentFieldDocumentation {
        if (label.isBlank() || url.getHost() == null
                || (!"https".equalsIgnoreCase(url.getScheme()) && !"http".equalsIgnoreCase(url.getScheme()))) {
            throw new IllegalArgumentException("Component field documentation needs a label and an HTTP or HTTPS URL");
        }
    }
}
