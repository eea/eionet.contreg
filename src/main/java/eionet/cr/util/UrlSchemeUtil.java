package eionet.cr.util;

import java.net.MalformedURLException;
import java.net.URL;

/**
 * Checks the scheme of URLs that the server is asked to fetch on behalf of a user, so that they cannot point at local files
 * (<code>file:</code>), JAR archives or other non-web schemes.
 */
public final class UrlSchemeUtil {

    /** Hide utility class constructor. */
    private UrlSchemeUtil() {
        // nothing
    }

    /**
     * @param url the URL as typed by the user
     * @return true if the URL is well formed and its scheme is http or https
     */
    public static boolean isHttpOrHttps(String url) {

        if (url == null) {
            return false;
        }
        try {
            String protocol = new URL(url.trim()).getProtocol();
            return "http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol);
        } catch (MalformedURLException e) {
            return false;
        }
    }
}
