package eionet.cr.web.action;

import java.io.IOException;
import java.net.URL;

import net.sourceforge.stripes.action.DefaultHandler;
import net.sourceforge.stripes.action.ForwardResolution;
import net.sourceforge.stripes.action.RedirectResolution;
import net.sourceforge.stripes.action.Resolution;
import net.sourceforge.stripes.action.UrlBinding;
import net.sourceforge.stripes.validation.ValidationMethod;

import org.openrdf.OpenRDFException;
import org.openrdf.repository.Repository;
import org.openrdf.repository.RepositoryConnection;
import org.openrdf.repository.RepositoryException;
import org.openrdf.rio.RDFFormat;

import virtuoso.sesame2.driver.VirtuosoRepository;
import eionet.cr.config.GeneralConfig;
import eionet.cr.util.UrlSchemeUtil;
import eionet.cr.util.sesame.SesameUtil;
import eionet.cr.web.action.admin.AdminWelcomeActionBean;

/**
 *
 */
@UrlBinding("/virtuosoHarvester.action")
public class VirtuosoHarvesterActionBean extends AbstractActionBean {

    /** */
    private String sourceUrl;

    /**
     * Only administrators may use this page. Anyone else is redirected to the admin welcome page, which shows the error, and the
     * event handler is not run. Runs for every event of this bean.
     */
    @ValidationMethod(priority = 1)
    public void validateUserAuthorised() {

        if (getUser() == null || !getUser().isAdministrator()) {
            addGlobalValidationError("You are not authorized for this operation!");
            getContext().setSourcePageResolution(new RedirectResolution(AdminWelcomeActionBean.class));
        }
    }

    /**
     *
     * @return
     */
    @DefaultHandler
    public Resolution view() {
        return new ForwardResolution("/pages/virtuosoHarvester.jsp");
    }

    /**
     *
     * @return
     * @throws OpenRDFException
     * @throws IOException
     */
    public Resolution harvest() throws OpenRDFException, IOException {

        if (!UrlSchemeUtil.isHttpOrHttps(sourceUrl)) {
            addWarningMessage("The source URL must be an http or https URL.");
            return new ForwardResolution("/pages/virtuosoHarvester.jsp");
        }

        String repoUrl = GeneralConfig.getRequiredProperty(GeneralConfig.VIRTUOSO_DB_URL);
        String repoUsr = GeneralConfig.getRequiredProperty(GeneralConfig.VIRTUOSO_DB_USR);
        String repoPwd = GeneralConfig.getRequiredProperty(GeneralConfig.VIRTUOSO_DB_PWD);

        boolean isSuccess = false;
        Repository repository = null;
        RepositoryConnection conn = null;
        try {
            repository = new VirtuosoRepository(repoUrl, repoUsr, repoPwd);
            repository.initialize();
            conn = repository.getConnection();

            // see http://www.openrdf.org/doc/sesame2/users/ch08.html#d0e1218
            // for what's a context
            org.openrdf.model.URI context = repository.getValueFactory().createURI(sourceUrl);

            // start transaction
            conn.setAutoCommit(false);

            // clear previous triples of this context
            conn.clear(context);

            // add the file's contents into repository and under this context
            conn.add(new URL(sourceUrl), sourceUrl, RDFFormat.RDFXML, context);

            // commit transaction
            conn.commit();

            // no transaction rollback needed, when reached this point
            isSuccess = true;
        } finally {

            if (!isSuccess) {
                SesameUtil.rollback(conn);
            }
            SesameUtil.close(conn);

            if (repository != null) {
                try {
                    repository.shutDown();
                } catch (RepositoryException e) {
                    // Ignore shutdown exceptions.
                }
            }
        }

        addSystemMessage("Successfully harvested!");
        return new ForwardResolution("/pages/virtuosoHarvester.jsp");
    }

    /**
     *
     * @return
     */
    public String getSourceUrl() {
        return sourceUrl;
    }

    /**
     *
     * @param sourceUrl
     */
    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

}
