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
package org.jolokia.it.core;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.jolokia.converter.types.ByteArrayData;
import org.jolokia.converter.types.RawData;

public class RawDataAttributes implements RawDataAttributesMBean {

    public static final String HELLO = "hello";
    public static final String WORLD = "world";

    private final RawDataAttributesMBean inner;

    public RawDataAttributes(RawDataAttributesMBean inner) {
        this.inner = inner;
    }

    @Override
    public byte[] getByteArray() {
        return "hello!".getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public byte[][] getByteArray2D() {
        return new byte[][] {
                HELLO.getBytes(StandardCharsets.US_ASCII),
                WORLD.getBytes(StandardCharsets.US_ASCII),
                "!".getBytes(StandardCharsets.US_ASCII)
        };
    }

    @Override
    public List<byte[]> getByteArrayInList() {
        return List.of(HELLO.getBytes(StandardCharsets.US_ASCII), WORLD.getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public Map<String, byte[]> getByteArrayInMap() {
        return Map.of(
                "HELLO", HELLO.getBytes(StandardCharsets.US_ASCII),
                "WORLD", WORLD.getBytes(StandardCharsets.US_ASCII)
        );
    }

    @Override
    public List<InputStream> getInputStreamInList() {
        return List.of(
                new ByteArrayInputStream(HELLO.getBytes(StandardCharsets.US_ASCII)),
                new ByteArrayInputStream(WORLD.getBytes(StandardCharsets.US_ASCII))
        );
    }

    @Override
    public Map<String, InputStream> getInputStreamInMap() {
        return Map.of(
                "HELLO", new ByteArrayInputStream(HELLO.getBytes(StandardCharsets.US_ASCII)),
                "WORLD", new ByteArrayInputStream(WORLD.getBytes(StandardCharsets.US_ASCII))
        );
    }

    @Override
    public byte[] getEmptyByteArray() {
        return new byte[0];
    }

    @Override
    public byte[] getNullByteArray() {
        // different from byte[0]
        return null;
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(getByteArray());
    }

    @Override
    public RawData getRawData() {
        return new ByteArrayData(getByteArray());
    }

    @Override
    public byte[] returnByteArray() {
        return getByteArray();
    }

    @Override
    public InputStream returnInputStream() {
        return new ByteArrayInputStream(getByteArray());
    }

    @Override
    public RawData returnRawData() {
        return new ByteArrayData(getByteArray());
    }

    @Override
    public RawDataAttributesMBean getInnerReadData() {
        return inner;
    }

    @Override
    public RawDataAttributesMBean returnInnerReadData() {
        return inner;
    }

}
