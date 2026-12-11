/*
 * Copyright 2009-2025 Roland Huss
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
package org.jolokia.client.httpclient5;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.apache.hc.client5.http.ConnectTimeoutException;
import org.apache.hc.client5.http.ContextBuilder;
import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.Credentials;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequest;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ConnectionRequestTimeoutException;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.jolokia.client.EscapeUtil;
import org.jolokia.client.HttpUtil;
import org.jolokia.client.JolokiaClientBuilder;
import org.jolokia.client.JolokiaQueryParameter;
import org.jolokia.client.JolokiaTargetConfig;
import org.jolokia.client.exception.JolokiaConnectException;
import org.jolokia.client.exception.JolokiaException;
import org.jolokia.client.exception.JolokiaHttpException;
import org.jolokia.client.exception.JolokiaTimeoutException;
import org.jolokia.client.request.HttpMethod;
import org.jolokia.client.request.JolokiaRequest;
import org.jolokia.client.response.JolokiaResponse;
import org.jolokia.client.spi.HttpClientSpi;
import org.jolokia.converter.types.RawData;
import org.jolokia.json.JSONArray;
import org.jolokia.json.JSONObject;
import org.jolokia.json.JSONStructure;
import org.jolokia.json.parser.ParseException;

/**
 * {@link HttpClientSpi} implementation based on Apache HttpClient 4
 */
public class Http5Client implements HttpClientSpi<HttpClient> {

    private final CloseableHttpClient client;
    private final JolokiaClientBuilder.Configuration config;
    private final URI jolokiaAgentUrl;
    private final HttpHost jolokiaHost;

    private final BasicCredentialsProvider credentialsProvider;
    private final AuthScope targetAuthScope;

    public Http5Client(CloseableHttpClient client, JolokiaClientBuilder.Configuration configuration, BasicCredentialsProvider credentialsProvider) {
        this.client = client;
        this.config = configuration;
        this.jolokiaAgentUrl = this.config.url();

        this.jolokiaHost = new HttpHost(jolokiaAgentUrl.getHost(), jolokiaAgentUrl.getPort());
        this.targetAuthScope = new AuthScope(jolokiaAgentUrl.getHost(), jolokiaAgentUrl.getPort());
        this.credentialsProvider = credentialsProvider;
    }

    @Override
    public HttpClient getClient(Class<HttpClient> clientClass) {
        if (clientClass.isAssignableFrom(client.getClass())) {
            return clientClass.cast(client);
        }
        return null;
    }

    @Override
    public <REQ extends JolokiaRequest, RES extends JolokiaResponse<REQ>>
    JSONStructure execute(REQ pRequest, HttpMethod method, Map<JolokiaQueryParameter, String> parameters, JolokiaTargetConfig targetConfig)
            throws JolokiaException {
        HttpUriRequest httpRequest = prepareRequest(pRequest, method, parameters, targetConfig);

        boolean raw = parameters != null && Boolean.parseBoolean(parameters.get(JolokiaQueryParameter.RAW_DATA));
        return execute(httpRequest, pRequest.getType().getValue(), raw);
    }

    @Override
    public <REQ extends JolokiaRequest, RES extends JolokiaResponse<REQ>>
    JSONStructure execute(List<REQ> pRequests, Map<JolokiaQueryParameter, String> parameters, JolokiaTargetConfig targetConfig)
            throws JolokiaException {
        HttpUriRequest httpRequest = prepareRequests(pRequests, parameters, targetConfig);

        return execute(httpRequest, "bulk", false);
    }

    @Override
    public void close() throws IOException {
        if (client != null) {
            client.close();
        }
    }

    // methods that help to convert between Jolokia requests/responses and HTTP requests/responses for Apache Http4 Client

    /**
     * Prepare an {@link HttpUriRequest} to send a {@link JolokiaRequest} over HTTP. {@link JolokiaTargetConfig} is used
     * from {@link JolokiaRequest#getTargetConfig()}} or from the argument (in that order)
     *
     * @param pRequest
     * @param method
     * @param parameters
     * @param pTargetConfig
     * @return
     * @param <REQ>
     */
    private <REQ extends JolokiaRequest>
    HttpUriRequest prepareRequest(REQ pRequest, HttpMethod method, Map<JolokiaQueryParameter, String> parameters, JolokiaTargetConfig pTargetConfig) {
        JolokiaTargetConfig targetConfig = HttpUtil.determineTargetConfig(pRequest, pTargetConfig);
        HttpMethod selectedMethod = HttpUtil.determineHttpMethod(pRequest, method, targetConfig);
        String queryParams = HttpUtil.toQueryString(parameters);

        Charset charset = config.contentCharset() == null ? StandardCharsets.UTF_8 : config.contentCharset();

        HttpUriRequest request = null;
        // GET request
        if (selectedMethod.equals(HttpMethod.GET)) {
            if (targetConfig != null) {
                throw new IllegalArgumentException("Proxy requests should be sent using POST method");
            }
            List<String> parts = pRequest.getRequestParts();
            // If parts == null then the request tells use there's nothing to encode as GET URL, so we must use POST
            // parts do NOT include operation type (list, read, write, exec, search, version, ...)
            if (parts != null) {
                String base = HttpUtil.prepareBaseUrl(jolokiaAgentUrl);
                StringBuilder requestPath = new StringBuilder(base);
                // operation type ALWAYS comes first
                requestPath.append(pRequest.getType().getValue());
                // and then operation specific "parts" (like mbean name, operation name, attribute name, ...
                for (String p : parts) {
                    requestPath.append("/");
                    requestPath.append(EscapeUtil.escape(p));
                }
                URI uri = HttpUtil.prepareFullUrl(jolokiaAgentUrl, requestPath.toString(), queryParams);

                request = new HttpGet(uri);
            }
        }

        if (request == null) {
            HttpPost postRequest = new HttpPost(HttpUtil.prepareFullUrl(jolokiaAgentUrl, jolokiaAgentUrl.getPath(), queryParams));
            JSONObject requestContent = HttpUtil.getJsonRequestContent(pRequest, targetConfig);
            postRequest.setEntity(new StringEntity(requestContent.toJSONString(), StandardCharsets.UTF_8));
            postRequest.addHeader(HttpHeaders.CONTENT_TYPE, ContentType.APPLICATION_JSON.getMimeType());
            request = postRequest;
        }

        return request;
    }

    /**
     * Prepare an {@link HttpUriRequest} to send multiple {@link JolokiaRequest Jolokia requests} over HTTP.
     * {@link JolokiaTargetConfig} is used from {@link JolokiaRequest#getTargetConfig()}} (independently for each
     * request) or from the argument (in that order)
     *
     * @param pRequests
     * @param parameters
     * @param pTargetConfig
     * @return
     * @param <REQ>
     */
    private <REQ extends JolokiaRequest>
    HttpUriRequest prepareRequests(List<REQ> pRequests, Map<JolokiaQueryParameter, String> parameters, JolokiaTargetConfig pTargetConfig) {
        String queryParams = HttpUtil.toQueryString(parameters);
        Charset charset = config.contentCharset() == null ? StandardCharsets.UTF_8 : config.contentCharset();

        JSONArray bulkRequest = new JSONArray(pRequests.size());
        for (REQ request : pRequests) {
            // each request (could be multiple types with REQ = ?) is added to the request JSON array
            JSONObject requestContent = HttpUtil.getJsonRequestContent(request, HttpUtil.determineTargetConfig(request, pTargetConfig));
            bulkRequest.add(requestContent);
        }

        HttpPost request = new HttpPost(HttpUtil.prepareFullUrl(jolokiaAgentUrl, jolokiaAgentUrl.getPath(), queryParams));
        // POST - we need to pass the body to the request
        request.setEntity(new StringEntity(bulkRequest.toJSONString(), StandardCharsets.UTF_8));
        request.addHeader(HttpHeaders.CONTENT_TYPE, ContentType.APPLICATION_JSON.getMimeType());

        return request;
    }

    /**
     * Private method that sends already prepared {@link HttpUriRequest HTTP requests}.
     *
     * @param httpRequest
     * @param requestType    for logging purpose
     * @param raw            whether to expect raw result and put byte array under {@code value} field of the response
     * @return
     */
    private JSONStructure execute(HttpUriRequest httpRequest, String requestType, boolean raw) throws JolokiaException {
        HttpClientContext httpContext = null;
        Credentials credentials = credentialsProvider.getCredentials(targetAuthScope, null);
        if (credentials instanceof UsernamePasswordCredentials basicAuth) {
            // https://github.com/apache/httpcomponents-client/blob/master/httpclient5/src/test/java/org/apache/hc/client5/http/examples/ClientPreemptiveBasicAuthentication.java
            httpContext = ContextBuilder.create()
                .useCredentialsProvider(credentialsProvider)
                .preemptiveBasicAuth(jolokiaHost, basicAuth)
                .build();
        }

        try {
            ProcessedResponse response = client.execute(httpRequest, httpContext,
                    new ProcessedResponseHttpClientResponseHandler(raw));
            int errorCode = response.code();

            if (errorCode != 200) {
                // no need to parse, because Jolokia JSON responses for errors are sent with HTTP 200 code
                throw new JolokiaHttpException("HTTP error " + errorCode + " sending " + requestType + " Jolokia request", errorCode);
            }

            Exception e = response.exception();
            if (e != null) {
                // we know that the only exception we can get here is ParseException, so we shouldn't
                // throw JolokiaRemoteException - but for compatibility reasons we do that
                String errorType = e.getClass().getName();
                String message = "Error parsing " + requestType + " response: " + e.getMessage();
                throw new JolokiaException(message);
            }

            JSONStructure json = response.json();
            if (json != null) {
                return json;
            }

            // no data at all
            throw new JolokiaException("No data received from the remote Jolokia Agent for " + requestType);
        } catch (ConnectException e) {
            String msg = "Cannot connect to " + jolokiaAgentUrl + ": " + e.getMessage();
            throw new JolokiaConnectException(msg, e);
        } catch (ConnectTimeoutException e) {
            String msg = "Connection timeout when sending " + requestType + " request to " + jolokiaAgentUrl + ": " + e.getMessage();
            throw new JolokiaTimeoutException(msg, e);
        } catch (ConnectionRequestTimeoutException e) {
            String msg = "Timeout getting pooled connection when sending " + requestType + " request to " + jolokiaAgentUrl + ": " + e.getMessage();
            throw new JolokiaTimeoutException(msg, e);
        } catch (IOException e) {
            String msg = "I/O exception when processing " + requestType + " request to " + jolokiaAgentUrl + ": " + e.getMessage();
            throw new JolokiaException(msg, e);
        }
    }

    private Charset determineEncoding(HttpEntity entity) {
        Charset encoding;
        String contentEncoding = entity == null ? null : entity.getContentEncoding();
        if (contentEncoding == null) {
            encoding = config.contentCharset() == null ? StandardCharsets.ISO_8859_1 : config.contentCharset();
        } else {
            encoding = Charset.forName(contentEncoding);
        }
        return encoding;
    }

    private boolean isRawResponseInvalid(ClassicHttpResponse response) {
        Header invalidRawResponse = response.getFirstHeader(RawData.JOLOKIA_RAW_RESPONSE_INVALID);
        return invalidRawResponse != null && invalidRawResponse.getValue().equals("1");
    }

    private boolean isRawResponseNull(ClassicHttpResponse response) {
        Header nullRawResponse = response.getFirstHeader(RawData.JOLOKIA_RAW_RESPONSE_NULL);
        return nullRawResponse != null && nullRawResponse.getValue().equals("1");
    }

    /**
     * A tuple representing initial processing of the HTTP response. It is created when there's no connection/IO
     * error and we got something that <em>may</em> be parsed as JSON. But eventually we may have a parsing error
     *
     * @param response
     * @param json
     * @param exception
     * @param code
     */
    private record ProcessedResponse(ClassicHttpResponse response, JSONStructure json, ParseException exception, int code) {
    }

    private class ProcessedResponseHttpClientResponseHandler implements HttpClientResponseHandler<ProcessedResponse> {
        private final boolean expectRaw;

        public ProcessedResponseHttpClientResponseHandler(boolean expectRaw) {
            this.expectRaw = expectRaw;
        }

        @Override
        public ProcessedResponse handleResponse(ClassicHttpResponse response) throws IOException {
            final boolean[] expectRaw = { this.expectRaw };
            HttpEntity entity = response.getEntity();
            try {
                Charset encoding = determineEncoding(entity);
                if (isRawResponseInvalid(response)) {
                    // Expect error JSON instead of binary data, so deserialize properly
                    expectRaw[0] = false;
                }
                if (expectRaw[0] && isRawResponseNull(response)) {
                    // special treatment of null byte[] response from JMX attribute or operation
                    JSONStructure json = HttpUtil.parseJsonResponse(null, null, true);
                    return new ProcessedResponse(response, json, null, response.getCode());
                } else {
                    if (entity != null && entity.getContent() != null) {
                        JSONStructure json = HttpUtil.parseJsonResponse(entity.getContent(), encoding, expectRaw[0]);
                        return new ProcessedResponse(response, json, null, response.getCode());
                    }
                }
                // nothing to parse, but no exception...
                return new ProcessedResponse(response, null, null, response.getCode());
            } catch (ParseException e) {
                return new ProcessedResponse(response, null, e, response.getCode());
            }
        }
    }

}
