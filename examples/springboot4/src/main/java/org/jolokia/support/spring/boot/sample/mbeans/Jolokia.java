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
package org.jolokia.support.spring.boot.sample.mbeans;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.jolokia.asn1.DERInteger;
import org.jolokia.asn1.DERObject;
import org.jolokia.asn1.DEROctetString;
import org.jolokia.asn1.DERSequence;
import org.jolokia.support.jmx.JsonMBean;

@JsonMBean
public class Jolokia implements JolokiaMBean {

    private Map<String, Object> statistics = Map.of(
        "temperature", new BigDecimal("36.6"),
        "kind", "JsonMBean"
    );

    @Override
    public Map<String, Object> getStatistics() {
        return statistics;
    }

    @Override
    public void setStatistics(Map<String, Object> statistics) {
        this.statistics = statistics;
    }

    @Override
    public byte[] getRawData() {
        return "I'm raw, but readable data".getBytes(StandardCharsets.ISO_8859_1);
    }

    @Override
    public InputStream getReallyRawData() {
        DERSequence seq = new DERSequence(new DERObject[] {
                new DERInteger(42),
                new DEROctetString(DEROctetString.DER_UTF8STRING_TAG, "I'm an UTF8STRING inside DER sequence together with an INTEGER")
        });
        return new ByteArrayInputStream(seq.getEncoded());
    }

}
