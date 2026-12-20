package org.wishy.browser;

import java.net.URI;
import java.net.URISyntaxException;

/** Only allow ordinary web pages as persistent launch targets. */
final class StreamySite {
    private StreamySite() {}

    private static URI page(String url) {
        if (url == null || url.length() > 8192) return null;
        try {
            URI uri = new URI(url);
            if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getPort() > 65535) return null;
            return "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())
                    ? uri : null;
        } catch (URISyntaxException ignored) {
            return null;
        }
    }

    static boolean canSave(String url) {
        return page(url) != null;
    }

    private static int port(URI uri) {
        if (uri.getPort() >= 0) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    static boolean sameOrigin(String home, String candidate) {
        URI a = page(home);
        URI b = page(candidate);
        return a != null && b != null && a.getScheme().equalsIgnoreCase(b.getScheme())
                && a.getHost().equalsIgnoreCase(b.getHost()) && port(a) == port(b);
    }
}
