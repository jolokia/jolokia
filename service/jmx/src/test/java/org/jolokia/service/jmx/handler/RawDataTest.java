/*
 * Copyright 2009-2026 Roland Huss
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
package org.jolokia.service.jmx.handler;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import javax.management.InstanceAlreadyExistsException;
import javax.management.InstanceNotFoundException;
import javax.management.JMException;
import javax.management.MBeanException;
import javax.management.MBeanRegistrationException;
import javax.management.MBeanServer;
import javax.management.MBeanServerConnection;
import javax.management.MalformedObjectNameException;
import javax.management.NotCompliantMBeanException;
import javax.management.ObjectName;
import javax.management.ReflectionException;

import org.jolokia.converter.types.RawData;
import org.jolokia.json.JSONArray;
import org.jolokia.json.JSONObject;
import org.jolokia.server.core.backend.BackendManager;
import org.jolokia.server.core.config.ConfigKey;
import org.jolokia.server.core.request.BadRequestException;
import org.jolokia.server.core.request.EmptyResponseException;
import org.jolokia.server.core.request.JolokiaExecRequest;
import org.jolokia.server.core.request.JolokiaReadRequest;
import org.jolokia.server.core.request.JolokiaRequestBuilder;
import org.jolokia.server.core.service.request.RequestHandler;
import org.jolokia.server.core.service.serializer.Serializer;
import org.jolokia.server.core.util.TestJolokiaContext;
import org.jolokia.service.jmx.LocalRequestHandler;
import org.jolokia.service.serializer.JolokiaSerializer;
import org.testng.annotations.AfterTest;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import static org.jolokia.server.core.util.RequestType.EXEC;
import static org.jolokia.server.core.util.RequestType.READ;
import static org.testng.Assert.assertTrue;
import static org.testng.AssertJUnit.assertEquals;

public class RawDataTest extends BaseHandlerTest {

    private BackendManager backendManager;

    private ObjectName oName;

    @BeforeClass
    public void setup() throws MalformedObjectNameException, MBeanException, InstanceAlreadyExistsException, IOException, NotCompliantMBeanException, ReflectionException {
        oName = new ObjectName("jolokia:test=read");
        MBeanServer server = getMBeanServer();
        server.registerMBean(new ReadData(new ReadData(null)), oName);

        LocalRequestHandler requestHandler = new LocalRequestHandler(0);
        TestJolokiaContext ctx = new TestJolokiaContext.Builder()
                .services(RequestHandler.class, requestHandler)
                .services(Serializer.class, new JolokiaSerializer())
                .build();
        ctx.init();
        backendManager = new BackendManager(ctx);
    }

    @AfterTest
    public void unregisterMBean() throws InstanceNotFoundException, MBeanRegistrationException, IOException {
        MBeanServerConnection conn = getMBeanServer();
        conn.unregisterMBean(oName);
    }

    private MBeanServer getMBeanServer() {
        return ManagementFactory.getPlatformMBeanServer();
    }

    @Test
    public void serializeRawByteArray() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .attribute("ByteArray").build();

        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof JSONArray);
        assertEquals(0x42L, ((JSONArray) result.get("value")).get(0));

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .operation("returnByteArray").build();

        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof JSONArray);
        assertEquals(0x42L, ((JSONArray) result.get("value")).get(0));
    }

    @Test
    public void fetchRawByteArray() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .attribute("ByteArray").build();

        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof byte[]);
        assertEquals(0x42L, ((byte[]) result.get("value"))[0]);

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .operation("returnByteArray").build();

        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof byte[]);
        assertEquals(0x42L, ((byte[]) result.get("value"))[0]);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeRawInputStream() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .attribute("InputStream").build();

        // no converter for (ByteArray)InputStream
        backendManager.handleRequest(req);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeRawInputStreamFromExec() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaExecRequest req = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .operation("returnInputStream").build();

        // no converter for (ByteArray)InputStream
        backendManager.handleRequest(req);
    }

    @Test
    public void fetchRawInputStream() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .attribute("InputStream").build();

        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof InputStream);

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .operation("returnInputStream").build();

        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof InputStream);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeRawData() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .attribute("RawData").build();

        // no converter for org.jolokia.converter.types.ByteArrayData
        backendManager.handleRequest(req);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeRawDataFromExec() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaExecRequest req = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .operation("returnRawData").build();

        // no converter for org.jolokia.converter.types.ByteArrayData
        backendManager.handleRequest(req);
    }

    @Test
    public void fetchRawData() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .attribute("RawData").build();

        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof RawData);

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .operation("returnRawData").build();

        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof RawData);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeFullInnerData() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .attribute("InnerReadData").build();

        // no converter for entire org.jolokia.converter.types.ByteArrayData (and parent
        // org.jolokia.converter.types.RawData) which on purpose doesn't have any getters
        backendManager.handleRequest(req);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void serializeFullInnerDataFromExec() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaExecRequest req = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .operation("returnInnerReadData").build();

        backendManager.handleRequest(req);
    }

    @Test
    public void fetchFullInnerData() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .attribute("InnerReadData").build();

        // can get raw result for non-raw type - it'll be changed into an error up the stack
        JSONObject result = backendManager.handleRequest(req);
        assertTrue(result.get("value") instanceof ReadData);
    }

    @Test
    public void fetchFullInnerDataFromExec() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaExecRequest req = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .operation("returnInnerReadData").build();

        // can get raw result for non-raw type - it'll be changed into an error up the stack
        JSONObject result = backendManager.handleRequest(req);
        assertTrue(result.get("value") instanceof ReadData);
    }

    @Test
    public void serializeInnerDataWithPath() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .attribute("InnerReadData")
                .path("byteArray").build();

        // Jolokia can serialize inner values even if parent bean can't be serialized as a whole
        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof JSONArray);
        assertEquals(42L, ((JSONArray) result.get("value")).get(1));

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "false")
                .operation("returnInnerReadData")
                .path("byteArray").build();

        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof JSONArray);
        assertEquals(42L, ((JSONArray) result.get("value")).get(1));
    }

    @Test
    public void fetchInnerDataWithPath() throws BadRequestException, JMException, IOException, EmptyResponseException {
        JolokiaReadRequest req = new JolokiaRequestBuilder(READ, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .attribute("InnerReadData")
                .path("byteArray").build();

        // Jolokia can serialize inner values even if parent bean can't be serialized as a whole
        JSONObject result = backendManager.handleRequest(req);

        assertTrue(result.get("value") instanceof byte[]);
        assertEquals(42L, ((byte[]) result.get("value"))[1]);

        JolokiaExecRequest exec = new JolokiaRequestBuilder(EXEC, oName)
                .option(ConfigKey.RAW_DATA, "true")
                .operation("returnInnerReadData")
                .path("byteArray").build();

        // Jolokia can serialize inner values even if parent bean can't be serialized as a whole
        result = backendManager.handleRequest(exec);

        assertTrue(result.get("value") instanceof byte[]);
        assertEquals(42L, ((byte[]) result.get("value"))[1]);
    }

}
