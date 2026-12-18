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
 * Checks who may delete values through the factsheet page ({@code /factsheet.action}, event {@code delete}): nobody without a
 * login, and a logged-in user only the values that he or she added (source = the user's own registrations).
 */
public class FactsheetDeleteTest {

    private static final String RESOURCE = "http://example.org/resource/1";
    private static final String LABEL = "http://www.w3.org/2000/01/rdf-schema#label";
    private static final String HARVESTED_SOURCE = "http://example.org/harvested.rdf";
    private static final String ALICE_REGISTRATIONS = "http://localhost/home/alice/registrations";
    private static final String BOB_REGISTRATIONS = "http://localhost/home/bob/registrations";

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
     * caller must be sent back to the plain view of the resource; a request that got as far as the delete would fail here on
     * the missing triple store, or end on the edit page.
     */
    @Test
    public void anonymousDeleteIsRefused() throws Exception {
        MockRoundtrip trip = new MockRoundtrip(ctx, FactsheetActionBean.class);
        trip.addParameter("uri", RESOURCE);
        trip.addParameter("rowId", "p1_o1");
        trip.addParameter("pred_p1", LABEL);
        trip.addParameter("obj_o1", "Harvested label");
        trip.addParameter("source_o1", HARVESTED_SOURCE);
        trip.execute("delete");

        String destination = trip.getDestination();
        assertTrue(destination, destination.startsWith("/factsheet.action"));
        assertTrue(destination, destination.contains("view="));
        assertFalse(destination, destination.contains("edit="));
    }

    @Test
    public void ownValueMayBeDeleted() {
        assertTrue(FactsheetActionBean.isOwnRegistration(LABEL, "My note", ALICE_REGISTRATIONS, ALICE_REGISTRATIONS));
    }

    @Test
    public void valueOfAnotherUserMayNotBeDeleted() {
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "Bob's note", BOB_REGISTRATIONS, ALICE_REGISTRATIONS));
    }

    @Test
    public void harvestedValueMayNotBeDeleted() {
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "Harvested label", HARVESTED_SOURCE, ALICE_REGISTRATIONS));
    }

    @Test
    public void sourceMustBeExactlyTheUsersRegistrations() {
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", ALICE_REGISTRATIONS + "/other", ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", "http://localhost/home/alice", ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", ALICE_REGISTRATIONS.toUpperCase(), ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", "", ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", null, ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, "x", null, null));
    }

    /**
     * A row that names no property or no value would otherwise act as "delete every value of this resource in that source".
     */
    @Test
    public void rowWithoutPropertyOrValueMayNotBeDeleted() {
        assertFalse(FactsheetActionBean.isOwnRegistration(null, "My note", ALICE_REGISTRATIONS, ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(LABEL, null, ALICE_REGISTRATIONS, ALICE_REGISTRATIONS));
        assertFalse(FactsheetActionBean.isOwnRegistration(null, null, ALICE_REGISTRATIONS, ALICE_REGISTRATIONS));
    }
}
