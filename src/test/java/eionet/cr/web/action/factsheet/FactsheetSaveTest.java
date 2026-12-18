package eionet.cr.web.action.factsheet;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import net.sourceforge.stripes.controller.DispatcherServlet;
import net.sourceforge.stripes.controller.StripesFilter;
import net.sourceforge.stripes.mock.MockRoundtrip;
import net.sourceforge.stripes.mock.MockServletContext;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Checks who may add values through the factsheet page ({@code /factsheet.action}, event {@code save}): nobody without a login,
 * and, for the folders and files of this registry, only the owner of the home folder or a user with the "update" permission in
 * the ACL. The checks below cover the part that needs no ACL files and no database: the refusal of a caller without a login, and
 * the decision which resources are folders or files of this registry and which of them are the user's own.
 */
public class FactsheetSaveTest {

    private static final String APP_HOME = "http://localhost/cr";
    private static final String ALICE_HOME = APP_HOME + "/home/alice";
    private static final String COMMENT = "http://www.w3.org/2000/01/rdf-schema#comment";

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

    /**
     * Runs the real Stripes request cycle (binding, validation, event handler) without a login and without a database. The
     * caller must be sent back to the plain view of the resource. Before, the request ended in a NullPointerException, which the
     * application answered with its error page and stack trace.
     */
    @Test
    public void anonymousSaveIsRefused() throws Exception {
        MockRoundtrip trip = new MockRoundtrip(ctx, FactsheetActionBean.class);
        trip.addParameter("uri", "http://example.org/resource/1");
        trip.addParameter("propertyUri", COMMENT);
        trip.addParameter("propertyValue", "note of a visitor");
        trip.execute("save");

        String destination = trip.getDestination();
        assertTrue(destination, destination.startsWith("/factsheet.action"));
        assertTrue(destination, destination.contains("view="));
        assertFalse(destination, destination.contains("edit="));
    }

    @Test
    public void homeAndProjectFoldersBelongToTheRegistry() {
        assertTrue(FactsheetActionBean.isRegistryFolderUri(APP_HOME + "/home", APP_HOME));
        assertTrue(FactsheetActionBean.isRegistryFolderUri(ALICE_HOME, APP_HOME));
        assertTrue(FactsheetActionBean.isRegistryFolderUri(ALICE_HOME + "/docs/report.xml", APP_HOME));
        assertTrue(FactsheetActionBean.isRegistryFolderUri(APP_HOME + "/project", APP_HOME));
        assertTrue(FactsheetActionBean.isRegistryFolderUri(APP_HOME + "/project/water/data.csv", APP_HOME));
    }

    @Test
    public void otherResourcesDoNotBelongToTheRegistryFolders() {
        assertFalse(FactsheetActionBean.isRegistryFolderUri("http://example.org/resource/1", APP_HOME));
        assertFalse(FactsheetActionBean.isRegistryFolderUri("http://example.org/home/alice", APP_HOME));
        assertFalse(FactsheetActionBean.isRegistryFolderUri(APP_HOME, APP_HOME));
        assertFalse(FactsheetActionBean.isRegistryFolderUri(APP_HOME + "/homepage", APP_HOME));
        assertFalse(FactsheetActionBean.isRegistryFolderUri(APP_HOME + "/projects", APP_HOME));
        assertFalse(FactsheetActionBean.isRegistryFolderUri(null, APP_HOME));
    }

    @Test
    public void ownHomeFolderAndItsContentAreTheUsersOwn() {
        assertTrue(FactsheetActionBean.isInFolder(ALICE_HOME, ALICE_HOME));
        assertTrue(FactsheetActionBean.isInFolder(ALICE_HOME + "/docs", ALICE_HOME));
        assertTrue(FactsheetActionBean.isInFolder(ALICE_HOME + "/docs/report.xml", ALICE_HOME));
    }

    /**
     * The home folder of "alice" must not open the home folder of "alicia", and a project folder is nobody's home folder.
     */
    @Test
    public void foldersOfOthersAreNotTheUsersOwn() {
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/home/bob", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/home/bob/docs", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/home/alicia", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/home/alicia/docs", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/home", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(APP_HOME + "/project/alice", ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(ALICE_HOME.toUpperCase(), ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(null, ALICE_HOME));
        assertFalse(FactsheetActionBean.isInFolder(ALICE_HOME, null));
    }
}
