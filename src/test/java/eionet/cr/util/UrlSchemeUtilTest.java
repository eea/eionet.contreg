package eionet.cr.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests for {@link UrlSchemeUtil}.
 */
public class UrlSchemeUtilTest {

    @Test
    public void acceptsHttpAndHttps() {
        assertTrue(UrlSchemeUtil.isHttpOrHttps("http://example.org/data.csv"));
        assertTrue(UrlSchemeUtil.isHttpOrHttps("https://example.org/data.csv"));
        assertTrue(UrlSchemeUtil.isHttpOrHttps("HTTPS://example.org/data.csv"));
        assertTrue(UrlSchemeUtil.isHttpOrHttps("  https://example.org/data.csv "));
    }

    @Test
    public void refusesLocalFilesAndOtherSchemes() {
        assertFalse(UrlSchemeUtil.isHttpOrHttps("file:///etc/passwd"));
        assertFalse(UrlSchemeUtil.isHttpOrHttps("file:/C:/Windows/win.ini"));
        assertFalse(UrlSchemeUtil.isHttpOrHttps("jar:file:/tmp/x.jar!/a"));
        assertFalse(UrlSchemeUtil.isHttpOrHttps("ftp://example.org/a.csv"));
    }

    @Test
    public void refusesEmptyAndMalformed() {
        assertFalse(UrlSchemeUtil.isHttpOrHttps(null));
        assertFalse(UrlSchemeUtil.isHttpOrHttps(""));
        assertFalse(UrlSchemeUtil.isHttpOrHttps("example.org/a.csv"));
        assertFalse(UrlSchemeUtil.isHttpOrHttps("not a url"));
    }
}
