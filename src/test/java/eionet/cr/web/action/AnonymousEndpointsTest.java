package eionet.cr.web.action;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.sourceforge.stripes.controller.DispatcherServlet;
import net.sourceforge.stripes.controller.StripesFilter;
import net.sourceforge.stripes.mock.MockRoundtrip;
import net.sourceforge.stripes.mock.MockServletContext;
import net.sourceforge.stripes.validation.ValidationErrors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import eionet.cr.dto.UrgentHarvestQueueItemDTO;
import eionet.cr.web.action.admin.AdminWelcomeActionBean;
import eionet.cr.web.security.CRUser;
import eionet.cr.web.util.WebConstants;

/**
 * Checks that the pages which used to be open to anonymous callers now refuse them, and still work for the people who need them.
 * Runs the real Stripes request cycle (binding, validation, event handler) without a database.
 */
public class AnonymousEndpointsTest {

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

    /** Where the refused callers are sent: the URL binding of {@link AdminWelcomeActionBean}. */
    private static final String ADMIN_WELCOME = "/admin";

    // ---- /virtuosoQuery.action ----

    @Test
    public void virtuosoQueryRefusesAnonymous() throws Exception {
        MockRoundtrip trip = trip(VirtuosoQueryActionBean.class, null);
        trip.addParameter("query", "SELECT * WHERE {?s ?p ?o}");
        trip.execute("query");
        assertEquals(ADMIN_WELCOME, trip.getDestination());
        assertNotNull(trip.getValidationErrors().get(ValidationErrors.GLOBAL_ERROR));
    }

    @Test
    public void virtuosoQueryRefusesLoggedInNonAdmin() throws Exception {
        MockRoundtrip trip = trip(VirtuosoQueryActionBean.class, user("someuser", false));
        trip.addParameter("query", "SELECT * WHERE {?s ?p ?o}");
        trip.execute("query");
        assertTrue(ADMIN_WELCOME.equals(trip.getDestination()));
    }

    @Test
    public void virtuosoQueryPageOpensForAdministrator() throws Exception {
        MockRoundtrip trip = trip(VirtuosoQueryActionBean.class, user("admin1", true));
        trip.execute();
        assertEquals("/pages/virtuosoQuery.jsp", trip.getDestination());
    }

    // ---- /virtuosoHarvester.action ----

    @Test
    public void virtuosoHarvesterRefusesAnonymous() throws Exception {
        MockRoundtrip trip = trip(VirtuosoHarvesterActionBean.class, null);
        trip.addParameter("sourceUrl", "http://example.org/data.rdf");
        trip.execute("harvest");
        assertTrue(ADMIN_WELCOME.equals(trip.getDestination()));
    }

    @Test
    public void virtuosoHarvesterRefusesLoggedInNonAdmin() throws Exception {
        MockRoundtrip trip = trip(VirtuosoHarvesterActionBean.class, user("someuser", false));
        trip.addParameter("sourceUrl", "http://example.org/data.rdf");
        trip.execute("harvest");
        assertTrue(ADMIN_WELCOME.equals(trip.getDestination()));
    }

    @Test
    public void virtuosoHarvesterRefusesLocalFileEvenForAdministrator() throws Exception {
        MockRoundtrip trip = trip(VirtuosoHarvesterActionBean.class, user("admin1", true));
        trip.addParameter("sourceUrl", "file:///etc/passwd");
        trip.execute("harvest");
        // stays on the page; the repository settings were never read and nothing was loaded
        assertEquals("/pages/virtuosoHarvester.jsp", trip.getDestination());
    }

    // ---- /harvestQueue.action remove ----

    private static UrgentHarvestQueueItemDTO item(int id, String owner) {
        UrgentHarvestQueueItemDTO dto = new UrgentHarvestQueueItemDTO();
        dto.setItemId(id);
        dto.setUserName(owner);
        return dto;
    }

    @Test
    public void queueRemoveLetsAdministratorRemoveAnyItem() {
        List<UrgentHarvestQueueItemDTO> queue = Arrays.asList(item(1, "alice"), item(2, "bob"));
        List<Integer> result = HarvestQueueActionBean.selectRemovableItems(Arrays.asList(1, 2), queue, user("root", true));
        assertEquals(Arrays.asList(1, 2), result);
    }

    @Test
    public void queueRemoveLetsUserRemoveOnlyOwnItems() {
        List<UrgentHarvestQueueItemDTO> queue = Arrays.asList(item(1, "alice"), item(2, "bob"), item(3, null));
        List<Integer> result = HarvestQueueActionBean.selectRemovableItems(Arrays.asList(1, 2, 3), queue, user("alice", false));
        assertEquals(Arrays.asList(1), result);
    }

    @Test
    public void queueRemoveIgnoresIdsThatAreNotInTheQueue() {
        List<UrgentHarvestQueueItemDTO> queue = Arrays.asList(item(1, "alice"));
        List<Integer> result = HarvestQueueActionBean.selectRemovableItems(Arrays.asList(99, null), queue, user("root", true));
        assertTrue(result.isEmpty());
    }

    @Test
    public void queueRemoveRemovesNothingWithoutUser() {
        List<UrgentHarvestQueueItemDTO> queue = Arrays.asList(item(1, "alice"));
        assertTrue(HarvestQueueActionBean.selectRemovableItems(Arrays.asList(1), queue, null).isEmpty());
        assertTrue(HarvestQueueActionBean.selectRemovableItems(Arrays.asList(1), new ArrayList<UrgentHarvestQueueItemDTO>(),
                user("alice", false)).isEmpty());
    }

    // ---- /uploadCSV.action upload ----

    @Test
    public void csvUploadFromUrlRefusesAnonymousBeforeFetchingAnything() throws Exception {
        MockRoundtrip trip = trip(UploadCSVActionBean.class, null);
        // the bean's own POST-only validation is skipped for GET, so the handler itself has to refuse
        trip.getRequest().setMethod("GET");
        trip.addParameter("folderUri", "http://localhost/home/alice");
        trip.addParameter("fileURL", "file:///etc/passwd");
        trip.execute("upload");
        assertTrue(trip.getDestination(), trip.getDestination().startsWith("/folder.action"));
    }
}
