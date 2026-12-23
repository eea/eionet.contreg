package eionet.cr.web.action;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import net.sourceforge.stripes.controller.DispatcherServlet;
import net.sourceforge.stripes.controller.StripesFilter;
import net.sourceforge.stripes.mock.MockRoundtrip;
import net.sourceforge.stripes.mock.MockServletContext;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import eionet.cr.dto.HarvestScriptDTO;
import eionet.cr.web.action.admin.harvestscripts.HarvestScriptActionBean;
import eionet.cr.web.action.admin.harvestscripts.HarvestScriptsActionBean;
import eionet.cr.web.security.CRUser;
import eionet.cr.web.util.WebConstants;

/**
 * Checks that the harvest script pages ({@code /admin/harvestScripts} and {@code /admin/harvestScript}) read scripts only for
 * administrators. Runs the real Stripes request cycle (binding, validation, event handler) without a database, so a request
 * that got as far as reading a script would fail here on the missing database.
 */
public class HarvestScriptsAccessTest {

    /** The page both action beans forward to. It shows "Access not allowed!" to callers who are not administrators. */
    private static final String SCRIPTS_PAGE = HarvestScriptsActionBean.SCRIPTS_CONTAINER_JSP;

    private static final int CLIPBOARD_SCRIPT_ID = 7;
    private static final String CLIPBOARD_SCRIPT_TITLE = "Script on the clipboard";

    private MockServletContext ctx;

    @Before
    public void setUp() {
        ctx = new MockServletContext("cr");
        Map<String, String> params = new HashMap<String, String>();
        params.put("ActionResolver.Packages", "eionet.cr.web.action");
        params.put("ActionBeanContext.Class", "eionet.cr.web.context.CRActionBeanContext");
        params.put("LocalePicker.Class", "eionet.cr.web.util.LocalePicker");
        ctx.addFilter(StripesFilter.class, "StripesFilter", params);
        ctx.setServlet(DispatcherServlet.class, "StripesDispatcher", null);
    }

    @After
    public void tearDown() {
        ctx.getFilters().get(0).destroy();
    }

    private static CRUser user(String name, final boolean admin) {
        return new CRUser(name) {
            @Override
            public boolean isAdministrator() {
                return admin;
            }
        };
    }

    private MockRoundtrip trip(Class<? extends AbstractActionBean> bean, CRUser user) {
        MockRoundtrip trip = new MockRoundtrip(ctx, bean);
        if (user != null) {
            trip.getRequest().getSession().setAttribute(WebConstants.USER_SESSION_ATTR, user);
        }
        return trip;
    }

    /**
     * Puts one script on the session's copy and paste clipboard. Showing a clipboard script is the one part of the script page
     * that needs no database, so it tells whether the page went on to read scripts for this caller.
     */
    private static void putScriptOnClipboard(MockRoundtrip trip) {
        HarvestScriptDTO script = new HarvestScriptDTO();
        script.setId(CLIPBOARD_SCRIPT_ID);
        script.setTitle(CLIPBOARD_SCRIPT_TITLE);
        script.setScript("SELECT ?s WHERE { ?s ?p ?o }");
        trip.getRequest().getSession().setAttribute(AbstractActionBean.SCRIPTS_CLIPBOARD, Collections.singletonList(script));
        trip.addParameter("clipboardItemId", String.valueOf(CLIPBOARD_SCRIPT_ID));
    }

    // ---- /admin/harvestScript (one script) ----

    @Test
    public void scriptIsNotReadForVisitor() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptActionBean.class, null);
        trip.addParameter("id", "1");
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertNull(trip.getActionBean(HarvestScriptActionBean.class).getTitle());
    }

    @Test
    public void scriptIsNotReadForLoggedInNonAdmin() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptActionBean.class, user("someuser", false));
        trip.addParameter("id", "1");
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertNull(trip.getActionBean(HarvestScriptActionBean.class).getTitle());
    }

    @Test
    public void clipboardScriptIsNotShownToNonAdmin() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptActionBean.class, user("someuser", false));
        putScriptOnClipboard(trip);
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertNull(trip.getActionBean(HarvestScriptActionBean.class).getTitle());
    }

    @Test
    public void scriptPageStillWorksForAdministrator() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptActionBean.class, user("admin1", true));
        putScriptOnClipboard(trip);
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertEquals(CLIPBOARD_SCRIPT_TITLE, trip.getActionBean(HarvestScriptActionBean.class).getTitle());
    }

    // ---- /admin/harvestScripts (the list) ----

    @Test
    public void scriptListIsNotReadForVisitor() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptsActionBean.class, null);
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertNull(trip.getActionBean(HarvestScriptsActionBean.class).getScripts());
    }

    @Test
    public void scriptListIsNotReadForLoggedInNonAdmin() throws Exception {
        MockRoundtrip trip = trip(HarvestScriptsActionBean.class, user("someuser", false));
        trip.addParameter("targetType", "TYPE");
        trip.addParameter("targetUrl", "http://example.org/ontology#Station");
        trip.execute();
        assertEquals(SCRIPTS_PAGE, trip.getDestination());
        assertNull(trip.getActionBean(HarvestScriptsActionBean.class).getScripts());
        assertNull(trip.getActionBean(HarvestScriptsActionBean.class).getTargets());
    }
}
