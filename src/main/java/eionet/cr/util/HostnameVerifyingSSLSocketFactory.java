package eionet.cr.util;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

import org.apache.commons.httpclient.params.HttpConnectionParams;
import org.apache.commons.httpclient.protocol.SecureProtocolSocketFactory;

/**
 * HTTPS socket factory for Commons HttpClient 3.x that also checks that the server's certificate matches the requested host name,
 * which HttpClient 3.x's own factory does not do.
 */
public class HostnameVerifyingSSLSocketFactory implements SecureProtocolSocketFactory {

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        return verifyHostname(socketFactory().createSocket(host, port));
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localAddress, int localPort) throws IOException {
        return verifyHostname(socketFactory().createSocket(host, port, localAddress, localPort));
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localAddress, int localPort, HttpConnectionParams params)
            throws IOException {

        int timeout = params == null ? 0 : params.getConnectionTimeout();
        if (timeout == 0) {
            return createSocket(host, port, localAddress, localPort);
        }

        Socket socket = new Socket();
        socket.bind(new InetSocketAddress(localAddress, localPort));
        socket.connect(new InetSocketAddress(host, port), timeout);
        return createSocket(socket, host, port, true);
    }

    @Override
    public Socket createSocket(Socket socket, String host, int port, boolean autoClose) throws IOException {
        return verifyHostname(socketFactory().createSocket(socket, host, port, autoClose));
    }

    @Override
    public boolean equals(Object obj) {
        return obj != null && obj.getClass().equals(getClass());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    private static SSLSocketFactory socketFactory() {
        return (SSLSocketFactory) SSLSocketFactory.getDefault();
    }

    private static Socket verifyHostname(Socket socket) {
        SSLSocket sslSocket = (SSLSocket) socket;
        SSLParameters sslParameters = sslSocket.getSSLParameters();
        sslParameters.setEndpointIdentificationAlgorithm("HTTPS");
        sslSocket.setSSLParameters(sslParameters);
        return sslSocket;
    }
}
