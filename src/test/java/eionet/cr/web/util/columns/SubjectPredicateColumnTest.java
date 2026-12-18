package eionet.cr.web.util.columns;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import eionet.cr.common.Predicates;
import eionet.cr.dto.ObjectDTO;
import eionet.cr.dto.SubjectDTO;
import eionet.cr.web.action.factsheet.ReferencesActionBean;

/**
 * Checks that the columns of the result lists (type search, simple search, references and the other pages that use
 * {@code subjectsResultList.jsp}) return text from the triple store as text and not as markup. That page writes the output of a
 * column into the table cell as it is, so a harvested value with HTML in it must come back escaped, while the links that the
 * columns build themselves must stay links. Needs no database.
 */
public class SubjectPredicateColumnTest {

    private static final String STATION = "http://example.org/station/1";
    private static final String NOTE = "http://example.org/schema#note";
    private static final String REGION = "http://example.org/schema#region";
    private static final String SCRIPT = "</td><script>alert(document.domain)</script><td>";
    private static final String SCRIPT_ESCAPED = "&lt;/td&gt;&lt;script&gt;alert(document.domain)&lt;/script&gt;&lt;td&gt;";

    @Test
    public void literalValueWithMarkupIsEscaped() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(NOTE, new ObjectDTO(SCRIPT, true));

        assertEquals(SCRIPT_ESCAPED, new SubjectPredicateColumn("Note", true, NOTE).format(subject));
    }

    @Test
    public void plainLiteralValueIsUnchanged() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(NOTE, new ObjectDTO("Closed in winter", true));

        assertEquals("Closed in winter", new SubjectPredicateColumn("Note", true, NOTE).format(subject));
    }

    @Test
    public void specialCharactersOfALiteralValueAreShownAsText() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(NOTE, new ObjectDTO("5 < 7 & \"quoted\"", true));

        assertEquals("5 &lt; 7 &amp; &quot;quoted&quot;", new SubjectPredicateColumn("Note", true, NOTE).format(subject));
    }

    @Test
    public void everyValueOfAListIsEscaped() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(NOTE, new ObjectDTO("first <b>", true));
        subject.addObject(NOTE, new ObjectDTO("second <i>", true));

        assertEquals("first &lt;b&gt;, second &lt;i&gt;", new SubjectPredicateColumn("Note", true, NOTE).format(subject));
    }

    @Test
    public void resourceValueIsStillAFactsheetLink() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(REGION, new ObjectDTO("http://example.org/region/north", false));

        String html = new SubjectPredicateColumn("Region", true, REGION).format(subject);

        assertTrue(html, html.startsWith("<a href=\"factsheet.action?uri=http%3A%2F%2Fexample.org%2Fregion%2Fnorth\""));
        assertTrue(html, html.endsWith(">north</a>"));
    }

    @Test
    public void labelWithMarkupIsEscapedInsideItsLink() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(Predicates.RDFS_LABEL, new ObjectDTO("Station <b>Beta</b>", true));

        String html = new SubjectPredicateColumn("Title", true, Predicates.RDFS_LABEL).format(subject);

        assertTrue(html, html.startsWith("<a href=\"factsheet.action?uri="));
        assertTrue(html, html.endsWith(">Station &lt;b&gt;Beta&lt;/b&gt;</a>"));
    }

    @Test
    public void cellWithoutValueIsANonBreakingSpace() {
        assertEquals("&nbsp;", new SubjectPredicateColumn("Note", true, NOTE).format(new SubjectDTO(STATION, false)));
    }

    @Test
    public void referencesTitleColumnEscapesLiteralValues() {
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject(NOTE, new ObjectDTO(SCRIPT, true));

        assertEquals(SCRIPT_ESCAPED, new SubjectPredicateRefsColumn("Note", true, NOTE).format(subject));
    }

    @Test
    public void relationshipColumnEscapesTheNameOfTheProperty() {
        String target = "http://example.org/station/2";
        ReferencesActionBean actionBean = new ReferencesActionBean();
        actionBean.setUri(target);

        // without a label, the name shown for a property is the last part of its URI
        SubjectDTO subject = new SubjectDTO(STATION, false);
        subject.addObject("http://example.org/schema#<img src=x onerror=alert(1)>", new ObjectDTO(target, false));

        String html = new ReferringPredicatesColumn(actionBean).format(subject);

        assertFalse(html, html.contains("<"));
        assertEquals("&lt;img src=x onerror=alert(1)&gt;", html);
    }
}
