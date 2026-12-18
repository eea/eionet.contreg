package eionet.cr.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * Tests for {@link HarvestUrlCheck}. Only IP addresses and listed host names are used, so no name is looked up.
 */
public class HarvestUrlCheckTest {

    private static final String WHITELIST = ".eionet.europa.eu,127.0.0.1,10.0.0.1";

    @Test
    public void refusesInternalAddresses() {
        String[] urls = {"http://10.255.255.1/", "http://172.16.0.1/", "http://192.168.1.10/rdf",
                "http://169.254.169.254/latest/meta-data/", "http://127.0.0.2:8080/", "http://0.0.0.0/", "https://10.10.0.1:8443/",
                "http://user@10.10.0.1/", "http://10.0.0.10/", "http://[::1]/", "http://[fe80::1]/", "http://[fd00::1]/",
                "http://[::ffff:10.10.0.1]/", "http://224.0.0.1/", "http:///path"};
        for (String url : urls) {
            assertEquals(url, HarvestUrlCheck.INTERNAL_ADDRESS_MESSAGE, HarvestUrlCheck.refusalReason(url, WHITELIST));
        }
    }

    @Test
    public void acceptsPublicAddresses() {
        assertNull(HarvestUrlCheck.refusalReason("http://192.0.2.10/data.rdf", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("https://203.0.113.5:8443/data.rdf", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("http://[2001:db8::1]/data.rdf", WHITELIST));
    }

    @Test
    public void acceptsListedHostsAndTheirSubdomains() {
        assertNull(HarvestUrlCheck.refusalReason("http://127.0.0.1:8181/simple-rdf.xml", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("http://10.0.0.1/", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("http://eionet.europa.eu/", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("https://cdr.eionet.europa.eu/envelope", WHITELIST));
        assertNull(HarvestUrlCheck.refusalReason("https://CDR.Eionet.Europa.EU./envelope", WHITELIST));
    }

    @Test
    public void refusesOtherSchemes() {
        assertEquals(HarvestUrlCheck.NOT_HTTP_MESSAGE, HarvestUrlCheck.refusalReason("ftp://192.0.2.10/a.rdf", WHITELIST));
        assertEquals(HarvestUrlCheck.NOT_HTTP_MESSAGE, HarvestUrlCheck.refusalReason("file:///etc/passwd", WHITELIST));
        assertEquals(HarvestUrlCheck.NOT_HTTP_MESSAGE, HarvestUrlCheck.refusalReason("jar:file:/tmp/x.jar!/a", WHITELIST));
        assertEquals(HarvestUrlCheck.NOT_HTTP_MESSAGE, HarvestUrlCheck.refusalReason("not a url", WHITELIST));
    }

    @Test
    public void emptyWhitelistSwitchesTheCheckOff() {
        assertNull(HarvestUrlCheck.refusalReason("http://10.255.255.1/", null));
        assertNull(HarvestUrlCheck.refusalReason("http://10.255.255.1/", ""));
        assertNull(HarvestUrlCheck.refusalReason("http://10.255.255.1/", " , . "));
        assertNull(HarvestUrlCheck.refusalReason("file:///etc/passwd", ""));
    }
}
