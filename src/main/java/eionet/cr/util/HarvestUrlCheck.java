package eionet.cr.util;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;

import eionet.cr.config.GeneralConfig;

/**
 * Decides whether the harvester may connect to a URL. Only http and https URLs are accepted, and a host that resolves to an
 * internal network address (loopback, private, link-local, multicast or unspecified) is refused unless it is on the list in
 * {@link GeneralConfig#HARVESTER_INTERNAL_HOSTS_WHITELIST}. An empty list switches the check off.
 */
public final class HarvestUrlCheck {

    /** Reason given for a URL that is not http or https. */
    public static final String NOT_HTTP_MESSAGE = "Only http and https URLs can be harvested.";

    /** Reason given for a URL whose host resolves to an internal network address. */
    public static final String INTERNAL_ADDRESS_MESSAGE = "URLs that point to an internal network address cannot be harvested.";

    /** Hide utility class constructor. */
    private HarvestUrlCheck() {
        // nothing
    }

    /**
     * @param url the URL the harvester would connect to
     * @return null if the URL may be harvested, otherwise the reason why not
     */
    public static String refusalReason(String url) {
        return refusalReason(url, GeneralConfig.getProperty(GeneralConfig.HARVESTER_INTERNAL_HOSTS_WHITELIST));
    }

    /**
     * @param url the URL the harvester would connect to
     * @param whitelist comma-separated hosts that may resolve to an internal address; a leading dot is optional and an entry
     *            also covers its subdomains
     * @return null if the URL may be harvested, otherwise the reason why not
     */
    static String refusalReason(String url, String whitelist) {

        List<String> allowedHosts = parseHosts(whitelist);
        if (allowedHosts.isEmpty()) {
            return null;
        }
        if (!UrlSchemeUtil.isHttpOrHttps(url)) {
            return NOT_HTTP_MESSAGE;
        }

        String host;
        try {
            host = normalizeHost(new URL(url.trim()).getHost());
        } catch (MalformedURLException e) {
            return NOT_HTTP_MESSAGE;
        }
        if (isListed(host, allowedHosts)) {
            return null;
        }

        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (isInternal(address)) {
                    return INTERNAL_ADDRESS_MESSAGE;
                }
            }
        } catch (UnknownHostException e) {
            return null;
        }
        return null;
    }

    private static boolean isInternal(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc;
    }

    private static boolean isListed(String host, List<String> allowedHosts) {
        for (String allowed : allowedHosts) {
            if (host.equals(allowed) || host.endsWith("." + allowed)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> parseHosts(String commaSeparatedHosts) {
        List<String> result = new ArrayList<>();
        if (commaSeparatedHosts == null) {
            return result;
        }
        for (String entry : commaSeparatedHosts.split(",")) {
            String host = normalizeHost(StringUtils.stripStart(entry.trim(), "."));
            if (!host.isEmpty()) {
                result.add(host);
            }
        }
        return result;
    }

    private static String normalizeHost(String host) {
        String normalized = StringUtils.removeEnd(StringUtils.trimToEmpty(host).toLowerCase(Locale.ROOT), ".");
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return normalized;
    }
}
