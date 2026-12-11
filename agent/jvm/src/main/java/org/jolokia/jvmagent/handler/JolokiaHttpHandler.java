/*
 * Copyright 2009-2013 Roland Huss
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jolokia.jvmagent.handler;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javax.security.auth.Subject;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpsExchange;
import org.jolokia.converter.json.ObjectToJsonConverter;
import org.jolokia.converter.types.RawData;
import org.jolokia.json.JSONObject;
import org.jolokia.jvmagent.ParsedUri;
import org.jolokia.jvmagent.security.CorsFilter;
import org.jolokia.server.core.config.ConfigKey;
import org.jolokia.server.core.http.BackChannelHolder;
import org.jolokia.server.core.http.HttpRequestHandler;
import org.jolokia.server.core.http.security.FetchMetadata;
import org.jolokia.server.core.request.BadRequestException;
import org.jolokia.server.core.request.BaseRequestHandler;
import org.jolokia.server.core.request.EmptyResponseException;
import org.jolokia.server.core.request.HttpSecurityException;
import org.jolokia.server.core.request.ProcessingParameters;
import org.jolokia.server.core.service.api.JolokiaContext;
import org.jolokia.server.core.service.api.Restrictor;
import org.jolokia.server.core.util.ContentTypeAndCharset;
import org.jolokia.server.core.util.IoUtil;
import org.jolokia.server.core.util.MimeTypeUtil;
import org.jolokia.json.JSONStructure;
import org.jolokia.server.core.util.ProxyHeaderUtil;
import org.jolokia.server.core.util.StringUtil;
import org.jolokia.server.core.util.SubjectAccess;

/**
 * HttpHandler for handling a Jolokia request
 *
 * @author roland
 * @since Mar 3, 2010
 */
public class JolokiaHttpHandler implements HttpHandler {

    // The HttpRequestHandler
    private final HttpRequestHandler requestHandler;

    // Context of this request
    private final String contextPath;

    // Global context
    private final JolokiaContext jolokiaContext;

    // whether to allow reverse DNS lookup for checking the remote host
    private final boolean allowDnsReverseLookup;

    // Backchannel Thread Pool (TODO: Optimize that for backchannel handling)
    private final Executor backChannelThreadPool = Executors.newCachedThreadPool();

    private final SimpleDateFormat rfc1123Format;

    private final SubjectAccess subjectAccess;

    // Whether to trust incoming X-Forwarded-For/X-Real-IP/Forwarded header, assuming that the top-most
    // trusted proxy discarded untrusted incoming values of these headers and initiated trusted value chain
    private final boolean trustProxyHeaders;

    // Whether to accept POST request with non-empty path info (ignored anyway) instead of returning HTTP 400
    // (which is the default behavior since 2.6.4)
    private final boolean acceptLegacyURLs;

    /**
     * Create a new HttpHandler for processing HTTP request
     *
     * @param pJolokiaContext jolokia context
     */
    public JolokiaHttpHandler(JolokiaContext pJolokiaContext) {
        this(pJolokiaContext, null, false);
    }

    /**
     * Create a new HttpHandler for processing HTTP request
     *
     * @param pJolokiaContext jolokia context
     * @param pRestrictor configured restrictor
     * @param pAuthenticationEnabled whether authenticator has been configured (for CORS purposes)
     */
    public JolokiaHttpHandler(JolokiaContext pJolokiaContext, Restrictor pRestrictor, boolean pAuthenticationEnabled) {
        jolokiaContext = pJolokiaContext;

        contextPath = jolokiaContext.getConfig(ConfigKey.AGENT_CONTEXT);

        requestHandler = new HttpRequestHandler(jolokiaContext, pRestrictor, pAuthenticationEnabled);
        allowDnsReverseLookup = Boolean.parseBoolean(jolokiaContext.getConfig(ConfigKey.ALLOW_DNS_REVERSE_LOOKUP));

        rfc1123Format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);

        subjectAccess = pJolokiaContext.getSubjectAccess();

        trustProxyHeaders = Boolean.parseBoolean(jolokiaContext.getConfig(ConfigKey.TRUST_PROXY_HEADERS));

        acceptLegacyURLs = Boolean.parseBoolean(jolokiaContext.getConfig(ConfigKey.ALLOW_POST_REQUESTS_WITH_PATH_INFO));
    }

    /**
     * Handle an incoming HTTP request. If the handler is not yet started, an exception is thrown. This is the
     * {@code com.sun.net.httpserver} equivalent of {@code org.jolokia.server.core.http.AgentServlet#handle()}.
     *
     * @param pHttpExchange the request/response object
     * @throws IOException if something fails during handling
     * @throws IllegalStateException if the handler has not yet been started
     */
    public void handle(final HttpExchange pHttpExchange) throws IOException {
        try {
            checkAuthentication(pHttpExchange);

            // check JAAS subject which may be set as an attribute by one of JDK HttpServer authenticator mechanisms.
            Subject subject = (Subject) pHttpExchange.getAttribute(ConfigKey.JAAS_SUBJECT_REQUEST_ATTRIBUTE);
            if (subject != null && subjectAccess != null)  {
                doHandleAs(subject, pHttpExchange);
            }  else {
                doHandle(pHttpExchange);
            }
        } catch (SecurityException exp) {
            // Can happen only if a subclass implements checkAuthentication which actually throws a SecurityException
            sendForbidden(pHttpExchange, exp);
        }
    }

    /**
     * Protocol based authentication checks called very early and before handling a request.
     * If the check fails a security exception must be thrown
     * <p>
     * The default implementation does nothing and should be overridden for a valid check.
     *
     * @param pHttpExchange exchange to check
     * @throws SecurityException if check fails.
     */
    protected void checkAuthentication(HttpExchange pHttpExchange) throws SecurityException { }

    /**
     * Handle the incoming request within a {@link java.security.PrivilegedAction} when a {@link Subject} was found.
     *
     * @param subject
     * @param pHttpExchange
     * @throws BadRequestException
     */
    private void doHandleAs(Subject subject, final HttpExchange pHttpExchange) throws IOException {
        try {
            subjectAccess.callAs(subject, () -> {
                doHandle(pHttpExchange);
                return null;
            });
        } catch (Exception e) {
            // Exception happens _only_ when the action has thrown an checked exception.
            // But we handle all java.lang.Throwables in the doHandle() method anyway.
            // SecurityException happens _only_ under a SecurityManager and it's being removed anyway.
            sendInternalServerError(pHttpExchange, new Exception(e.getMessage() == null ? e.getClass().getName() : e.getMessage()));
        }
    }

    /**
     * Handle the incoming request. All exceptions during request processing are caught and turned into a Jolokia
     * JSON error. The only exception thrown is when the handled exception (turned into JSON) can't be sent back.
     *
     * @param pExchange the request/response object
     * @throws IOException thrown only if there's an issue sending the response.
     */
    public void doHandle(HttpExchange pExchange) throws IOException {
        JSONStructure json;
        int returnCode = 200;

        URI uri = pExchange.getRequestURI();
        ParsedUri parsedUri = new ParsedUri(uri, contextPath);

        ProcessingParameters processingParameters;
        boolean rawResponse;
        // mimeType for sending raw response. JSON is sent only with application/json or text/plain
        String mimeTypeForRaw = null;
        String dispositionFileName = null;

        Boolean corsPreflight = CorsFilter.corsPreflight.get();
        CorsFilter.corsPreflight.remove();

        try {
            // no need to check for non-GET "config", as these are rejected by org.jolokia.jvmagent.security.ConfigEndpoint

            // handle requests for raw responses
            Map<String, String[]> parameterMap = parsedUri.getParameterMap();
            processingParameters = BaseRequestHandler.getProcessingParameter(jolokiaContext, parameterMap);
            rawResponse = processingParameters.getAsBoolean(ConfigKey.RAW_DATA);
            if (rawResponse) {
                String[] mimeValue = parameterMap.get(ConfigKey.MIME_TYPE.getKeyValue());
                mimeTypeForRaw = mimeValue != null && mimeValue.length > 0 ? mimeValue[0] : null;
                if (mimeTypeForRaw == null || mimeTypeForRaw.trim().isEmpty()) {
                    mimeTypeForRaw = "application/octet-stream";
                }
                if (!MimeTypeUtil.isValidRawMimeType(mimeTypeForRaw)) {
                    // super careful with user-provided parameters
                    throw new BadRequestException("Invalid MIME type");
                }
                dispositionFileName = processingParameters.get(ConfigKey.RAW_DATA_FILENAME);
                if (dispositionFileName != null && !StringUtil.isFileNameValidForContentDisposition(dispositionFileName)) {
                    throw new BadRequestException("Invalid file name");
                }
            }

            // Set back channel - for notification handling
            prepareBackChannel(pExchange);

            // Check access policy
            String scheme = pExchange instanceof HttpsExchange ? "https" : "http";
            InetSocketAddress address = pExchange.getRemoteAddress();
            String remoteHost = allowDnsReverseLookup ? address.getHostName() : null;

            Headers headers = pExchange.getRequestHeaders();

            String realIp = headers.getFirst("X-Real-IP");
            String forwardedFor = headers.getFirst("X-Forwarded-For");
            String forwarded = headers.getFirst("Forwarded");
            String[] addressChain = ProxyHeaderUtil.addressChain(trustProxyHeaders, address.getAddress().getHostAddress(), realIp, forwardedFor, forwarded);
            String fmSite = headers.getFirst("Sec-Fetch-Site");
            String fmMode = headers.getFirst("Sec-Fetch-Mode");
            String fmDest = headers.getFirst("Sec-Fetch-Dest");
            FetchMetadata fetchMetadata = new FetchMetadata(fmSite, fmMode, fmDest);
            // for the purpose of checking access (not for CORS handling) we indeed fallback to Referer when
            // there's no Origin
            requestHandler.checkAccess(scheme, remoteHost, addressChain, extractOrigin(pExchange, true), fetchMetadata);

            if (corsPreflight != null && corsPreflight) {
                handleCorsPreflightRequest(pExchange, rawResponse);
                return;
            }

            // If a callback is given, check this is a valid javascript function name
            validateCallbackIfGiven(parsedUri);

            // Dispatch for the proper HTTP request method
            String method = pExchange.getRequestMethod();
            if ("GET".equalsIgnoreCase(method)) {
                setHeaders(pExchange, rawResponse);
                json = executeGetRequest(parsedUri, processingParameters);
            } else if ("POST".equalsIgnoreCase(method)) {
                setHeaders(pExchange, rawResponse);
                json = executePostRequest(parsedUri, processingParameters, pExchange);
            } else if ("OPTIONS".equalsIgnoreCase(method)) {
                throw new BadRequestException("HTTP Method OPTIONS is supported only for CORS preflight requests.");
            } else {
                throw new BadRequestException("HTTP Method " + method + " is not supported.");
            }
        } catch (BadRequestException exp) {
            String response = "400 (Bad Request)\n";
            if (exp.getMessage() != null) {
                response += "\n" + exp.getMessage() + "\n";
            }
            pExchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
            pExchange.sendResponseHeaders(400, response.length());
            OutputStream os = pExchange.getResponseBody();
            os.write(response.getBytes());
            os.close();
            return;
        } catch (EmptyResponseException exp) {
            // Don't close the connection, this is used for `Content-Type: text/event-stream` for notifications
            // which will be sent using org.jolokia.service.notif.sse.SseHeartBeat
            return;
        } catch (Throwable exp) {
            // handle exception not handled by org.jolokia.server.core.http.HttpRequestHandler()
            // so for example should not be JMX exceptions
            json = requestHandler.handleThrowable(exp);
            // error JSONs are always serialized
            rawResponse = false;
            if (exp instanceof HttpSecurityException hse) {
                // Historically, Jolokia was returning HTTP 200 even if the response had status=403.
                // We could change it in the future.
//                returnCode = hse.getCode();
            }
        } finally {
            releaseBackChannel();
        }

        if (json == null) {
            sendInternalServerError(pExchange, new Exception("Internal Server Error (no JSON response)"));
        } else {
            if (rawResponse && json instanceof JSONObject wrapper) {
                if (wrapper.containsKey(".error")) {
                    // error response is never raw
                    pExchange.getResponseHeaders().set(RawData.JOLOKIA_RAW_RESPONSE_INVALID, "1");
                    rawResponse = false;
                }
                if (wrapper.get("status") instanceof Number n && n.intValue() == 304) {
                    rawResponse = false;
                }
            }
            if (rawResponse && json instanceof JSONObject wrapper) {
                Object rawData = wrapper.get("value");
                if (rawData == null || ObjectToJsonConverter.isRawType(rawData.getClass())) {
                    sendRawResponse(pExchange, rawData, returnCode, mimeTypeForRaw, dispositionFileName);
                } else {
                    // we wasted a lot of cycles to get the response, the client want's it raw, but the value
                    // is not supported to be streamed as raw data by Jolokia...
                    // We'll return Jolokia error JSON that uses status:400, with HTTP 200 code. This is
                    // fine in Jolokia protocol when everything roughly is ok and we can process the request.
                    // Here we simply can't have raw serialization. We just need to send special header, so the
                    // caller knows to actually parse JSON error response
                    json = requestHandler.getErrorJSON(400, new IllegalArgumentException("Can't stream the response as raw data"), null);
                    pExchange.getResponseHeaders().set(RawData.JOLOKIA_RAW_RESPONSE_INVALID, "1");
                    sendResponse(pExchange, parsedUri, json, 200);
                }
                return;
            }
            sendResponse(pExchange, parsedUri, json, returnCode);
        }
    }

    private void prepareBackChannel(HttpExchange pExchange) {
        BackChannelHolder.set(new HttpExchangeBackChannel(pExchange, backChannelThreadPool));
    }

    private void releaseBackChannel() {
        BackChannelHolder.remove();
    }

    private void validateCallbackIfGiven(ParsedUri pUri) {
        String callback = pUri.getParameter(ConfigKey.CALLBACK.getKeyValue());
        if (callback != null && !MimeTypeUtil.isValidCallback(callback)) {
            throw new IllegalArgumentException("Invalid callback name given, which must be a valid javascript function name");
        }
    }

    // ========================================================================

    // Used for checking origin or referer is an origin policy is enabled
    private String extractOrigin(HttpExchange pExchange, boolean fallbackToReferer) {
        Headers headers = pExchange.getRequestHeaders();
        String origin = headers.getFirst("Origin");
        if (origin == null && fallbackToReferer) {
            origin = headers.getFirst("Referer");
        }
        return origin != null ? origin.trim().replaceAll("[\\n\\r]*","") : null;
    }

    /**
     * Handle a GET request, where all the parameters come from the URI/headers
     *
     * @param parsedUri
     * @param parameters
     * @return
     * @throws EmptyResponseException
     * @throws BadRequestException
     */
    private JSONStructure executeGetRequest(ParsedUri parsedUri, ProcessingParameters parameters) throws EmptyResponseException, BadRequestException {
        return requestHandler.handleGetRequest(parsedUri.getUri().toString(), parsedUri.getPathInfo(), parameters);
    }

    /**
     * Handle a POST request, where the incoming data should also be read from the HTTP request body
     *
     * @param pUri
     * @param parameters
     * @param pExchange
     * @return
     * @throws IOException
     * @throws EmptyResponseException
     * @throws BadRequestException
     */
    private JSONStructure executePostRequest(ParsedUri pUri, ProcessingParameters parameters, HttpExchange pExchange) throws IOException, EmptyResponseException, BadRequestException {
        // for POST requests we really should not expect _any_ path info - the endpoint should be precisely the
        // context path (or context path with trailing slash)
        if (!acceptLegacyURLs && !pUri.getPathInfo().isEmpty()) {
            pExchange.getResponseHeaders().add("Connection", "close");
            pExchange.sendResponseHeaders(400, -1);
            return null;
        }

        Headers headers = pExchange.getRequestHeaders();
        ContentTypeAndCharset parsed = MimeTypeUtil.parseContentType(headers.getFirst("Content-Type"));

        if (!("application/json".equalsIgnoreCase(parsed.contentType()) || parsed.contentType() == null)) {
            // null for programmatic clients (even `curl` sends "application/x-www-form-urlencoded" by default)
            throw new BadRequestException("Unsupported Content-Type");
        }

        String encoding = parsed.charset();
        if (encoding != null) {
            try {
                Charset.forName(encoding);
            } catch (UnsupportedCharsetException | IllegalCharsetNameException e) {
                throw new BadRequestException("Unsupported Content-Type charset");
            }
        }

        InputStream is = pExchange.getRequestBody();
        return requestHandler.handlePostRequest(pUri.toString(), is, encoding, parameters);
    }

    /**
     * Handle preflight CORS request after detecting that proper headers are present.
     *
     * @param pExchange
     * @param rawResponse
     */
    private void handleCorsPreflightRequest(HttpExchange pExchange, boolean rawResponse) throws IOException, BadRequestException {
        Headers requestHeaders = pExchange.getRequestHeaders();

        // should not be empty when this method is called
        String origin = extractOrigin(pExchange, false);
        // we don't care about Access-Control-Request-Method - we'll simply return what we allow
        // and browser will simply not send the actual request when something doesn't match
        String preflightRequestHeaders = requestHeaders.getFirst("Access-Control-Request-Headers");

        Map<String, String> respHeaders
                = requestHandler.handleCorsPreflightRequest(origin, preflightRequestHeaders);

        Headers responseHeaders = pExchange.getResponseHeaders();

        if (rawResponse) {
            // allow reading Jolokia hints about raw response
            responseHeaders.set("Access-Control-Expose-Headers",
                    RawData.JOLOKIA_RAW_RESPONSE_NULL + "," + RawData.JOLOKIA_RAW_RESPONSE_INVALID);
        }
        for (Map.Entry<String, String> entry : respHeaders.entrySet()) {
            String name = entry.getKey();
            if ("Vary".equalsIgnoreCase(name)) {
                responseHeaders.add(entry.getKey(), entry.getValue());
            } else {
                responseHeaders.set(entry.getKey(), entry.getValue());
            }
        }

        // always send 204 - browser will reject the preflight response (and not perform the actual request)
        // by checking the Access-Control-Allow-* headers - not HTTP response code
        pExchange.sendResponseHeaders(204, -1);
        pExchange.getResponseBody().close();
    }

    /**
     * Set response headers for non-preflight requests. This method combines configuration of CORS headers
     * and cache related headers.
     *
     * @param pExchange
     * @param rawResponse
     */
    private void setHeaders(HttpExchange pExchange, boolean rawResponse) {
        String origin = extractOrigin(pExchange, false);
        Map<String, String> corsHeaders = requestHandler.prepareCorsResponseHeaders(origin);
        Headers headers = pExchange.getResponseHeaders();
        if (corsHeaders != null) {
            if (rawResponse) {
                // allow reading Jolokia hints about raw response
                headers.set("Access-Control-Expose-Headers",
                        RawData.JOLOKIA_RAW_RESPONSE_NULL + "," + RawData.JOLOKIA_RAW_RESPONSE_INVALID);
            }
            corsHeaders.forEach((name, value) -> {
                if ("Vary".equals(name)) {
                    headers.add(name, value);
                } else {
                    headers.set(name, value);
                }
            });
        }

        // the below headers are the same as in org.jolokia.server.core.http.AgentServlet.setNoCacheHeaders()
        // Avoid caching at all costs
        headers.set("Cache-Control", "no-cache");

        // Check for a date header and set it accordingly to the recommendations of
        // RFC-2616. See also {@link AgentServlet#setNoCacheHeaders()}
        // Issue: #71
        Calendar cal = Calendar.getInstance();
        headers.set("Date",formatHeaderDate(cal.getTime()));
        // 1h  in the past since it seems, that some servlet set the date header on their
        // own so that it cannot be guaranteed that these headers are really equals.
        // It happened on Tomcat that "Date:" was finally set *before* "Expires:" in the final
        // answers sometimes which seems to be an implementation peculiarity from Tomcat
        cal.add(Calendar.HOUR, -1);
        headers.set("Expires",formatHeaderDate(cal.getTime()));
    }

    /**
     * Should be used only under a SecurityManager or if this handler is reimplemented with special
     * {@link #checkAuthentication(HttpExchange)}
     *
     * @param pExchange
     * @param securityException
     * @throws IOException
     */
    private void sendForbidden(HttpExchange pExchange, SecurityException securityException) throws IOException {
        String response = "403 (Forbidden)\n";
        if (securityException != null && securityException.getMessage() != null) {
            response += "\n" + securityException.getMessage() + "\n";
        }
        pExchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        pExchange.sendResponseHeaders(403, response.length());
        OutputStream os = pExchange.getResponseBody();
        os.write(response.getBytes());
        os.close();
    }

    /**
     * Called when we can't produce a Jolokia JSON response or error.
     *
     * @param pExchange
     * @param exception
     * @throws IOException
     */
    private void sendInternalServerError(HttpExchange pExchange, Exception exception) throws IOException {
        String response = "500 (Internal Server Error)\n";
        if (exception != null && exception.getMessage() != null) {
            response += "\n" + exception.getMessage() + "\n";
        }
        pExchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        pExchange.getResponseHeaders().add("Connection", "close");
        pExchange.sendResponseHeaders(500, response.length());
        OutputStream os = pExchange.getResponseBody();
        os.write(response.getBytes());
        os.close();
    }

    private void sendResponse(HttpExchange pExchange, ParsedUri pParsedUri, JSONStructure pJson, int httpCode) throws IOException {
        Headers headers = pExchange.getResponseHeaders();
        headers.set("Content-Type", getMimeType(pParsedUri) + "; charset=utf-8");
        headers.add("Connection", "close");
        pExchange.sendResponseHeaders(httpCode, 0);
        Writer writer = new OutputStreamWriter(pExchange.getResponseBody(), StandardCharsets.UTF_8);

        String callback = pParsedUri.getParameter(ConfigKey.CALLBACK.getKeyValue());
        IoUtil.streamResponseAndClose(writer, pJson, callback != null && MimeTypeUtil.isValidCallback(callback) ? callback : null);
        pExchange.getResponseBody().close();
    }

    private void sendRawResponse(HttpExchange pExchange, Object rawData, int httpCode,
                                 String mimeType, String dispositionFileName) throws IOException {
        Headers headers = pExchange.getResponseHeaders();
        // all 3 cases handled
        headers.set("Content-Type", mimeType);
        headers.add("Connection", "close");
        headers.set("X-Content-Type-Options", "nosniff");
        if (dispositionFileName != null) {
            headers.set("Content-Disposition", "attachment; filename=\"" + dispositionFileName + "\"");
        } else {
            headers.set("Content-Disposition", "attachment");
        }
        if (rawData instanceof byte[] array) {
            if (array.length == 0) {
                pExchange.sendResponseHeaders(httpCode, -1L);
                pExchange.getResponseBody().close();
            } else {
                pExchange.sendResponseHeaders(httpCode, array.length);
                try (BufferedOutputStream out = new BufferedOutputStream(pExchange.getResponseBody())) {
                    new ByteArrayInputStream(array).transferTo(out);
                }
            }
        } else if (rawData instanceof InputStream stream) {
            try (stream; BufferedOutputStream out = new BufferedOutputStream(pExchange.getResponseBody())) {
                pExchange.sendResponseHeaders(httpCode, 0L);
                stream.transferTo(out);
            }
        } else if (rawData instanceof RawData raw) {
            try (raw; BufferedOutputStream out = new BufferedOutputStream(pExchange.getResponseBody())) {
                long len = raw.length();
                if (len > 0) {
                    pExchange.sendResponseHeaders(httpCode, len);
                } else if (len == 0) {
                    // no response
                    pExchange.sendResponseHeaders(httpCode, -1L);
                } else {
                    // chunked
                    pExchange.sendResponseHeaders(httpCode, 0L);
                }
                if (len != 0) {
                    raw.writeTo(out);
                }
                // try-with-resources will close in and out streams - even if sendResponseHeaders throws
                // an exception
            }
        } else {
            headers.set(RawData.JOLOKIA_RAW_RESPONSE_NULL, "1");
            pExchange.sendResponseHeaders(httpCode, -1L);
            pExchange.getResponseBody().close();
        }
    }

    private void sendAllJSON(HttpExchange pExchange, ParsedUri pParsedUri, JSONStructure pJson) throws IOException {
        OutputStream out = null;
        try {
            Headers headers = pExchange.getResponseHeaders();
            if (pJson != null) {
                headers.set("Content-Type", getMimeType(pParsedUri) + "; charset=utf-8");
                String json = pJson.toJSONString();
                String callback = pParsedUri.getParameter(ConfigKey.CALLBACK.getKeyValue());
                String content = callback != null && MimeTypeUtil.isValidCallback(callback) ? callback + "(" + json + ");" : json;
                byte[] response = content.getBytes(StandardCharsets.UTF_8);
                pExchange.sendResponseHeaders(200, response.length);
                out = pExchange.getResponseBody();
                out.write(response);
            } else {
                headers.set("Content-Type", "text/plain");
                pExchange.sendResponseHeaders(200, -1);
            }
        } finally {
            if (out != null) {
                // Always close in order to finish the request.
                // Otherwise, the thread blocks.
                out.close();
            }
        }
    }

    // Get the proper mime type according to configuration
    private String getMimeType(ParsedUri pParsedUri) {
        return MimeTypeUtil.getResponseMimeType(
            pParsedUri.getParameter(ConfigKey.MIME_TYPE.getKeyValue()),
            jolokiaContext.getConfig(ConfigKey.MIME_TYPE),
            pParsedUri.getParameter(ConfigKey.CALLBACK.getKeyValue()));
    }


    private String formatHeaderDate(Date date) {
        rfc1123Format.setTimeZone(TimeZone.getTimeZone("GMT"));
        return rfc1123Format.format(date);
    }

}
