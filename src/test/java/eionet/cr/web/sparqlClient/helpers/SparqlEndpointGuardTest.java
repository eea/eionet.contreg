/*
 * The contents of this file are subject to the Mozilla Public
 * License Version 1.1 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of
 * the License at http://www.mozilla.org/MPL/
 *
 * Software distributed under the License is distributed on an "AS
 * IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing
 * rights and limitations under the License.
 *
 * The Original Code is Content Registry 3
 *
 * The Initial Owner of the Original Code is European Environment
 * Agency. Portions created by Zero Technologies are Copyright
 * (C) European Environment Agency.  All Rights Reserved.
 *
 * Contributor(s):
 */

package eionet.cr.web.sparqlClient.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link SparqlEndpointGuard} (VG-031): what an anonymous caller may and may not send to the public
 * SPARQL endpoint. Every refused query below reached a host on the private network before the guard existed, or
 * is a variation of one that did.
 */
public class SparqlEndpointGuardTest {

    /** A host that only the database can reach. */
    private static final String INTERNAL_URL = "http://10.0.0.1/";

    /** One backslash, kept out of the string literals so that neither Java nor an editor reads it as an escape. */
    private static final String BACKSLASH = String.valueOf((char) 92);

    private static void assertRefused(String query) {
        assertNotNull("Expected the query to be refused: " + query,
                SparqlEndpointGuard.findForbiddenAnonymousConstruct(query));
    }

    private static void assertAccepted(String query) {
        assertNull("Expected the query to be accepted: " + query,
                SparqlEndpointGuard.findForbiddenAnonymousConstruct(query));
    }

    private static String select(String call) {
        return "SELECT (" + call + "('" + INTERNAL_URL + "')) AS ?x WHERE {}";
    }

    @Test
    public void refusesFunctionsThatOpenNetworkConnections() {
        assertEquals("the function bif:http_get", SparqlEndpointGuard.findForbiddenAnonymousConstruct(select("bif:http_get")));
        assertEquals("the function sql:http_client",
                SparqlEndpointGuard.findForbiddenAnonymousConstruct(select("sql:HTTP_CLIENT")));
        assertRefused(select("bif:http_client"));
        assertRefused(select("bif:http_client_internal"));
        assertRefused(select("bif:http_pipeline"));
        assertRefused(select("bif:tcpip_gethostbyname"));
        assertRefused(select("bif:soap_client"));
        assertRefused(select("bif:ldap_search"));
    }

    @Test
    public void refusesAnyFunctionThatIsNotOnTheList() {
        assertRefused(select("bif:file_to_string"));
        assertRefused(select("bif:system"));
        assertRefused(select("bif:exec"));
        assertRefused(select("bif:some_function_added_in_a_later_virtuoso"));
        assertRefused(select("sql:some_procedure"));
    }

    @Test
    public void ignoresUpperAndLowerCase() {
        assertRefused(select("BIF:HTTP_GET"));
        assertRefused(select("Sql:Http_Client"));
        assertAccepted("SELECT (BIF:LCASE('ABC')) AS ?x WHERE {}");
    }

    @Test
    public void refusesTheFunctionNamespacesUnderAnotherPrefix() {
        assertRefused("PREFIX b: <bif:> " + select("b:http_get"));
        assertRefused("PREFIX s: <sql:> " + select("s:HTTP_CLIENT"));
        assertRefused("PREFIX x: <http://www.openlinksw.com/schemas/bif#> " + select("x:http_get"));
        assertRefused(select("<bif:http_get>"));
        assertRefused(select("<http://www.openlinksw.com/schemas/bif#http_get>"));
        // the prefix and the first part of the name put together give "bif:http_get"
        assertRefused("PREFIX p: <bi> " + select("p:f:http_get"));
    }

    @Test
    public void refusesNamesWrittenWithEscapes() {
        assertRefused(select("bif:http" + BACKSLASH + "_get"));
        assertRefused(select("bif:http" + BACKSLASH + "u005Fget"));
        assertRefused(select(BACKSLASH + "u0062if:http_get"));
        assertRefused(select("bif:http" + BACKSLASH + "U0000005Fget"));
        assertRefused(select("bif:lcase%5F"));
        // an escape that decodes to another escape
        assertRefused(select(BACKSLASH + "u005Cu0062if:http_get"));
    }

    @Test
    public void refusesStoredProceduresCalledByBareName() {
        assertRefused(select("<HTTP_CLIENT>"));
        assertRefused("PREFIX p: <> " + select("p:HTTP_CLIENT"));
        assertRefused("PREFIX p: <HTTP_> " + select("p:CLIENT"));
        assertRefused("PREFIX p:<>" + select("p:HTTP_CLIENT"));
        assertRefused("PREFIX # comment\n p: # comment\n <> " + select("p:HTTP_CLIENT"));
        assertRefused("BASE <HTTP_> " + select("<CLIENT>"));
        assertRefused(select("<DB.DBA.HTTP_CLIENT>"));
    }

    @Test
    public void refusesSettingsThatCopyTextIntoTheGeneratedSql() {
        assertRefused("define sql:select-option \"order\" SELECT ?s WHERE { ?s ?p ?o } LIMIT 1");
        assertRefused("define sql:table-option \"LOOP\" SELECT ?s WHERE { ?s ?p ?o } LIMIT 1");
        assertRefused("SELECT ?s WHERE { ?s ?p ?o OPTION (TABLE_OPTION \"LOOP\") } LIMIT 1");
        assertRefused("SELECT ?s WHERE { ?s ?p ?o OPTION (table_option \"LOOP\") } LIMIT 1");
    }

    @Test
    public void acceptsOrdinaryQueries() {
        assertAccepted("SELECT ?s ?p ?o WHERE { ?s ?p ?o } LIMIT 10");
        assertAccepted("ASK { ?s ?p ?o }");
        assertAccepted("CONSTRUCT { ?s ?p ?o } WHERE { ?s ?p ?o } LIMIT 1");
        assertAccepted("PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>\n"
                + "PREFIX cr: <http://cr.eionet.europa.eu/ontologies/contreg.rdf#>\n"
                + "SELECT ?s ?label WHERE { ?s a cr:File ; rdfs:label ?label . "
                + "FILTER (xsd:integer(?size) > 10 && regex(?label, \"report\", \"i\")) } ORDER BY ?label");
        assertAccepted("SELECT ?s WHERE { ?s <http://xmlns.com/foaf/0.1/mbox> <mailto:someone@example.org> . "
                + "?s ?p <urn:uuid:123e4567-e89b-12d3-a456-426614174000> }");
        assertAccepted("define input:same-as \"yes\" SELECT ?s WHERE { ?s ?p ?o } LIMIT 1");
        // a variable or IRI that only contains the word "service"
        assertAccepted("SELECT ?service WHERE { ?service <http://example.org/hasService> ?o } LIMIT 10");
    }

    @Test
    public void acceptsComparisonsAndLiteralsWithAngleBrackets() {
        assertAccepted("SELECT ?s WHERE { ?s ?p ?a . ?s ?q ?b . FILTER (?a < 5 && ?b > 3) }");
        assertAccepted("SELECT ?s WHERE { ?s ?p ?a . ?s ?q ?b . FILTER(?a<5&&?b>3) }");
        assertAccepted("SELECT ?s WHERE { ?s ?p ?a . ?s ?q ?b . FILTER(?a<=?b||?b>=?a) }");
        assertAccepted("SELECT (REPLACE(?o, \"<[^>]+>\", \"\") AS ?text) WHERE { ?s ?p ?o }");
        assertAccepted("SELECT ?s WHERE { ?s ?p ?o . FILTER (CONTAINS(?o, \"<br/>\")) }");
        assertAccepted("SELECT ?s WHERE { ?s ?p \"caf" + BACKSLASH + "u00E9\" }");
    }

    @Test
    public void refusesABareNameInAngleBracketsEvenInsideALiteral() {
        // Known limitation: the check does not try to tell literals from the rest of the query, on purpose.
        assertRefused("SELECT ?s WHERE { ?s ?p ?o . FILTER (CONTAINS(?o, \"<b>\")) }");
    }

    @Test
    public void acceptsTheHarmlessFunctions() {
        assertAccepted("SELECT ?s WHERE { ?s ?p ?o . ?o bif:contains 'water' } LIMIT 10");
        assertAccepted("SELECT ?s WHERE { ?s ?p ?o . ?o bif:contains \"'air quality'\". }");
        assertAccepted("SELECT (bif:lcase('ABC')) AS ?x WHERE {}");
        assertAccepted("SELECT ?s bif:either(bif:isnull(?l), bif:substring(str(?s), 1, 10), ?l) AS ?label "
                + "WHERE { ?s ?p ?l } ORDER BY bif:lcase(?l)");
        assertAccepted("SELECT ?s WHERE { ?s ?p ?geo . "
                + "FILTER (bif:st_intersects(?geo, bif:st_point(4.35, 50.85), 10)) }");
        assertAccepted("SELECT ?s (sql:group_concat(?o, ', ')) AS ?all (sql:sample(?o)) AS ?one "
                + "WHERE { ?s ?p ?o } GROUP BY ?s");
        assertAccepted("SELECT ?y WHERE { ?s ?p ?d . FILTER (bif:year(?d) = 2020 && bif:datediff('day', ?d, bif:now()) > 1) }");
    }

    @Test
    public void acceptsThePrefixesDeclaredWithTheirOwnDefault() {
        assertAccepted("PREFIX bif: <bif:> SELECT ?s WHERE { ?s ?p ?o . ?o bif:contains 'water' }");
        assertAccepted("prefix sql: <sql:>\nSELECT (sql:sample(?o)) AS ?x WHERE { ?s ?p ?o }");
        // still checked by name
        assertRefused("PREFIX bif: <bif:> " + select("bif:http_get"));
        // bif: given another meaning
        assertRefused("PREFIX bif: <sql:> " + select("bif:HTTP_CLIENT"));
    }

    @Test
    public void messageContainsPlainCharactersOnly() {
        String message = SparqlEndpointGuard.findForbiddenAnonymousConstruct(
                "PREFIX p: <x$y> SELECT (bif:a.b-c('<script>{0}')) AS ?x WHERE {}");
        assertNotNull(message);
        assertTrue("Unexpected characters in: " + message, message.matches("[A-Za-z0-9 _.:/#,()?\\-]+"));
    }

    @Test
    public void handlesNullAndBlank() {
        assertAccepted(null);
        assertAccepted("   ");
    }

    @Test
    public void graphUriMustBeAPlainIri() {
        assertTrue(SparqlEndpointGuard.isSafeGraphUri("http://cr.eionet.europa.eu/harvetstedfile.rdf"));
        assertTrue(SparqlEndpointGuard.isSafeGraphUri("urn:example:graph"));
        assertTrue(SparqlEndpointGuard.isSafeGraphUri(null));
        assertTrue(SparqlEndpointGuard.areSafeGraphUris(null));
        assertTrue(SparqlEndpointGuard.areSafeGraphUris(new String[] {"http://a/", "http://b/#c"}));

        // the value that carried a whole query of its own
        assertFalse(SparqlEndpointGuard.isSafeGraphUri(
                "http://a> SELECT (bif:http_get('" + INTERNAL_URL + "')) AS ?x WHERE { ?s ?p <http://b"));
        assertFalse(SparqlEndpointGuard.isSafeGraphUri("http://a>"));
        assertFalse(SparqlEndpointGuard.isSafeGraphUri("http://a b"));
        assertFalse(SparqlEndpointGuard.isSafeGraphUri("http://a\n"));
        assertFalse(SparqlEndpointGuard.isSafeGraphUri("http://a\"b"));
        assertFalse(SparqlEndpointGuard.areSafeGraphUris(new String[] {"http://a/", "http://b> x"}));
    }
}
