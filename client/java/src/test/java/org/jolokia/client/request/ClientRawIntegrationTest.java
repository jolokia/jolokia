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
package org.jolokia.client.request;

import java.util.Map;
import javax.management.MalformedObjectNameException;

import org.jolokia.client.JolokiaQueryParameter;
import org.jolokia.client.exception.JolokiaException;
import org.jolokia.client.exception.JolokiaRemoteException;
import org.jolokia.client.response.JolokiaExecResponse;
import org.jolokia.client.response.JolokiaReadResponse;
import org.jolokia.client.response.JolokiaResponse;
import org.jolokia.json.JSONArray;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

public class ClientRawIntegrationTest extends AbstractClientIntegrationTest {

    @Test
    public void serializedByteArray() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadResponse res = jolokiaClient.execute(new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray"));
        JSONArray array = res.getValue();
        assertEquals(array.size(), 6);
    }

    @Test(expectedExceptions = JolokiaRemoteException.class)
    public void serializedInputStream() throws MalformedObjectNameException, JolokiaException {
        jolokiaClient.execute(new JolokiaReadRequest(itSetup.getRawMBean(), "InputStream"));
    }

    @Test
    public void serializedInputStreamWithPath() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "InputStream");
        req.setPath("unknown");
        // this is how Jolokia filters out missing attributes on beans
        JolokiaResponse<JolokiaReadRequest> response = jolokiaClient.execute(req);
        assertNull(response.getValue());
    }

    @Test
    public void readString() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getAttributeMBean(), "File");
        try {
            jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
            fail("Expected JolokiaRemoteException for a non-raw value");
        } catch (JolokiaRemoteException e) {
            assertEquals(e.getStatus(), 400);
            assertEquals(e.getResponse().get("error"), "Can't stream the response as raw data");
        }
    }

    @Test
    public void readMissingAttribute() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getAttributeMBean(), "UnknownAttribute");
        try {
            jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
            fail("Expected JolokiaRemoteException for a non-raw value");
        } catch (JolokiaRemoteException e) {
            assertEquals(e.getStatus(), 404);
            assertEquals(e.getResponse().get("error"), "No such attribute: UnknownAttribute");
        }
    }

    @Test
    public void readByteArray() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        assertEquals(array.length, 6);
        assertEquals(new String(array), "hello!");

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readByteArrayElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray");
        req.setPath("0");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "false"));
        Number firstItem = res.getValue();
        assertEquals(firstItem, (long) 'h');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readByteArray2DElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray2D");
        req.setPath("0");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "false"));
        JSONArray firstWord = res.getValue();
        assertEquals(firstWord.get(0), (long) 'h');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawByteArrayElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray");
        req.setPath("0");
        try {
            jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
            fail("Expected JolokiaRemoteException for a non-raw value");
        } catch (JolokiaRemoteException e) {
            assertEquals(e.getStatus(), 400);
            assertEquals(e.getResponse().get("error"), "Can't stream the response as raw data");
        }
    }

    @Test
    public void readRawByteArray2DElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArray2D");
        req.setPath("0");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'h');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawByteArrayInListElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArrayInList");
        req.setPath("0");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'h');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawInputStreamInListElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "InputStreamInList");
        req.setPath("0");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'h');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawByteArrayInMapElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "ByteArrayInMap");
        req.setPath("WORLD");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'w');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawInputStreamInMapElement() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "InputStreamInMap");
        req.setPath("WORLD");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'w');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readRawByteArrayInTabularAndCompositeData() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getMxBean(), "MapOfArrays");
        req.setPath("World");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] firstWord = res.getValue();
        assertEquals(firstWord[0], (byte) 'W');

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readEmptyByteArray() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "EmptyByteArray");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        assertEquals(array.length, 0);
    }

    @Test
    public void readNullByteArray() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "NullByteArray");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        assertNull(array);
    }

    @Test
    public void readInputStream() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "InputStream");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        assertEquals(array.length, 6);
        assertEquals(new String(array), "hello!");

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void readInputStreamWithPath() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "InputStream");
        req.setPath("unknown");
        // this is how Jolokia filters out missing attributes on beans
        JolokiaResponse<JolokiaReadRequest> response = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        assertNull(response.getValue());
    }

    @Test
    public void returnInputStream() throws MalformedObjectNameException, JolokiaException {
        JolokiaExecRequest req = new JolokiaExecRequest(itSetup.getRawMBean(), "returnInputStream");
        JolokiaExecResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        assertEquals(array.length, 6);
        assertEquals(new String(array), "hello!");

        assertNotNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

    @Test
    public void returnNestedInputStream() throws MalformedObjectNameException, JolokiaException {
        JolokiaExecRequest req = new JolokiaExecRequest(itSetup.getRawMBean(), "returnInnerReadData");
        req.setPath("inputStream");
        JolokiaExecResponse res = jolokiaClient.execute(req, Map.of(JolokiaQueryParameter.RAW_DATA, "true"));
        byte[] array = res.getValue();
        // this is intended, as InputStream bean properties are ignored
        assertNull(array);
    }

    @Test
    public void readRawData() throws MalformedObjectNameException, JolokiaException {
        JolokiaReadRequest req = new JolokiaReadRequest(itSetup.getRawMBean(), "RawData");
        JolokiaReadResponse res = jolokiaClient.execute(req, Map.of(
                JolokiaQueryParameter.RAW_DATA, "true",
                JolokiaQueryParameter.INCLUDE_REQUEST, "false"
        ));
        byte[] array = res.getValue();
        assertEquals(array.length, 6);
        assertEquals(new String(array), "hello!");

        assertNull(res.getRequest());
        assertNotNull(res.getResponseTimestamp());
    }

}
