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
package org.jolokia.converter.types;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * <p>Special, internal type for MBean operation results and attributes that should not be serialized into JSON.</p>
 *
 * <p>Normally, Jolokia serializes everything that comes out of MBeans and uses special mechanisms (serializers,
 * simplifiers) to handle non-obvious data. All {@link javax.management.openmbean.OpenType} are also handled.<br />
 * However since 2.7.0 there's an option to return binary data as-is without any serialization. This interface
 * was created for {@code jdk.management.jfr.FlightRecorderMXBean#readStream(long)}, so we don't deal with big JSON
 * arrays of numbers and simply use the binary data.</p>
 */
public interface RawData extends Closeable {

    /**
     * A header value to be sent when the response can't really be sent as raw data. Useful for Jolokia
     * clients that need to know if everything is returned as expected.
     */
    String JOLOKIA_RAW_RESPONSE_INVALID = "X-jolokia-raw-response-invalid";

    /**
     * A header that allows to distinguish between empty byte array and null byte array when receiving
     * raw responses from Jolokia
     */
    String JOLOKIA_RAW_RESPONSE_NULL = "X-jolokia-raw-response-null";

    /**
     * Cleanup method invoked in <em>broken paths</em> to prevent leaking.
     * @param pValue
     */
    static void closeQuietly(Object pValue) {
        if (pValue instanceof InputStream is) {
            try {
                is.close();
            } catch (IOException ignored) {
                // be quiet here
            }
        }
        if (pValue instanceof RawData raw) {
            try {
                raw.close();
            } catch (IOException ignored) {
                // be quiet here
            }
        }
    }

    /**
     * Returns the length of raw data. Easy for byte arrays, but for unknown data (like {@link java.io.InputStream},
     * negative value may be returned to use HTTP chunked encoding.
     *
     * @return length of the raw data or {@code -1} (or any negative value) if the length is unknown.
     */
    long length();

    /**
     * Stream the raw data to target {@link OutputStream}. The output stream is not closed after writing.
     *
     * @param out
     * @throws IOException
     */
    void writeTo(OutputStream out) throws IOException;

}
