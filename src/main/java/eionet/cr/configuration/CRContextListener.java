package eionet.cr.configuration;

import eionet.cr.config.GeneralConfig;
import eionet.cr.util.HostnameVerifyingSSLSocketFactory;
import org.apache.commons.httpclient.protocol.Protocol;
import org.apache.commons.httpclient.protocol.ProtocolSocketFactory;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

@WebListener
public class CRContextListener implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent servletContextEvent) {
        servletContextEvent.getServletContext().setInitParameter("appDispName", GeneralConfig.getProperty("config.application.displayName"));
        servletContextEvent.getServletContext().setInitParameter("templateCacheFolder", GeneralConfig.getProperty("application.eea.template.folder"));
        servletContextEvent.getServletContext().setInitParameter("useCentralAuthenticationService", GeneralConfig.getProperty("useCentralAuthenticationService"));
        servletContextEvent.getServletContext().setInitParameter("enableEEAFunctionality", GeneralConfig.getProperty("enableEEAFunctionality"));
		Protocol.registerProtocol("https", new Protocol("https", (ProtocolSocketFactory) new HostnameVerifyingSSLSocketFactory(), 443));
    }

    @Override
    public void contextDestroyed(ServletContextEvent servletContextEvent) {

    }
}
