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
package org.jolokia.server.core.util;

import org.testng.annotations.Test;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class MimeTypeUtilTest {

    @Test
    public void mimeTypes() {
        assertFalse(MimeTypeUtil.isValidRawMimeType("application"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("application/anything/"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("application/anything/more"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("application/anything"));

        assertFalse(MimeTypeUtil.isValidRawMimeType("multipart/form-data"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("message/rfc822"));

        assertTrue(MimeTypeUtil.isValidRawMimeType("text/plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("text/plain;charset=utf-8"));

        assertFalse(MimeTypeUtil.isValidRawMimeType("te.xt/plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("te-xt/plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("te_xt/plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("te+xt/plain"));

        assertTrue(MimeTypeUtil.isValidRawMimeType("text/plain+xml"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("text/pl.ain+xml"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("text/pl.a_in+xml"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("text/pl.a_i-n+xml"));

        assertFalse(MimeTypeUtil.isValidRawMimeType("text/.plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("text/-plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("text/+plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("text/_plain"));

        assertFalse(MimeTypeUtil.isValidRawMimeType("/plain"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("text/"));

        assertFalse(MimeTypeUtil.isValidRawMimeType("message/p"));
        assertFalse(MimeTypeUtil.isValidRawMimeType("multipart/p"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("messag/p"));
        assertTrue(MimeTypeUtil.isValidRawMimeType("multipar/p"));
    }

}
