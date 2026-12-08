package org.jolokia.server.core.util;

import java.util.regex.Pattern;

/**
 * Helper class for handling proper response mime types
 *
 * @author roland
 * @since 24.01.18
 */
public class MimeTypeUtil {

    public static final String[] ACCEPTED_MIME_TYPES = { "application/json", "text/plain" };

    /**
     * Extract the response mime type. This value is calculated for different situations:
     * <p>
     * <ul>
     * <li>If a callback is given and its valid, the mime type is "text/javascript"</li>
     * <li>Otherwise:
     * <ul>
     * <li>If a valid mimeType is given in the request ("text/plain", "application/json"), then this
     * MIME type is returned</li>
     * <li>If another mimeType is given, then default "application/json" is used</li>
     * <li>If no mimeType is given then a given default mime type is used, but also sanitized
     * as described above</li>
     * </ul>
     * </li>
     * </ul>
     *
     * @param pRequestMimeType the mimetype given in the request
     * @param defaultMimeType  the default mime type to use if none is given in the request
     * @param pCallback        a callback given (can be null)
     */
    public static String getResponseMimeType(String pRequestMimeType, String defaultMimeType, String pCallback) {

        // For a valid given callback, return "text/javascript" for proper inclusion
        if (pCallback != null && isValidCallback(pCallback)) {
            return "text/javascript";
        }

        // Pick up mime time from request, but sanitize
        if (pRequestMimeType != null) {
            return sanitize(pRequestMimeType);
        }

        // Use the given default mime type (possibly picked up from a configuration)
        return sanitize(defaultMimeType);
    }

    /**
     * Checks whether the mime type coming from {@link org.jolokia.server.core.config.ConfigKey#MIME_TYPE} is not
     * malicious.
     * @param pRequestMimeType
     * @return
     */
    public static boolean isValidRawMimeType(String pRequestMimeType) {
        // See https://www.iana.org/assignments/media-types
        // the longest mime types I found are (length = 84):
        //  - application/vnd.openxmlformats-officedocument.wordprocessingml.document.glossary+xml
        //  - application/vnd.openxmlformats-officedocument.spreadsheetml.volatileDependencies+xml
        //  - application/vnd.openxmlformats-officedocument.spreadsheetml.pivotCacheDefinition+xml
        // https://datatracker.ietf.org/doc/html/rfc6838#section-4.2:
        // > <type-name> and <subtype-name> SHOULD be limited to 64 characters.

        if (pRequestMimeType == null) {
            return false;
        }

        // one and only one slash
        int len = pRequestMimeType.length();
        int slash = pRequestMimeType.indexOf('/');
        if (slash <= 0 || slash == len - 1 || pRequestMimeType.indexOf('/', slash + 1) >= 0) {
            return false;
        }

        int sLen = len - slash - 1;

        if (slash > 64 || sLen > 84) {
            return false;
        }

        // no multipart types here
        if (pRequestMimeType.regionMatches(true, 0, "message/", 0, 8)
                || pRequestMimeType.regionMatches(true, 0, "multipart/", 0, 10 )) {
            return false;
        }

        // we don't allow parameters, so ';' is invalid
        // https://datatracker.ietf.org/doc/html/rfc822#section-3.3
        // https://datatracker.ietf.org/doc/html/rfc6838#section-4.2 - a bit more strict, only [a-zA-Z0-9._+-]
        for (int i = 0; i < slash; i++) {
            char c = pRequestMimeType.charAt(i);
            if ((int) c >= 48 && (int) c <= 57) {
                // DIGIT
                continue;
            }
            if ((int) c >= 65 && (int) c <= 90 || (int) c >= 97 && (int) c <= 122) {
                // ALPHA
                continue;
            }
            return false;
        }
        for (int i = slash + 1; i < slash + 1 + sLen; i++) {
            char c = pRequestMimeType.charAt(i);
            if ((int) c >= 48 && (int) c <= 57) {
                // DIGIT
                continue;
            }
            if ((int) c >= 65 && (int) c <= 90 || (int) c >= 97 && (int) c <= 122) {
                // ALPHA
                continue;
            }
            if (i > slash + 1) {
                if (c == '.' || c == '-' || c == '_' || c == '+') {
                    continue;
                }
            }
            return false;
        }

        return true;
    }

    /**
     * Gets the content type and charset from the HTTP header
     * @param contentTypeHeader
     * @return
     */
    public static ContentTypeAndCharset parseContentType(String contentTypeHeader) {
        String contentType = null;
        String encoding = null;

        if (contentTypeHeader != null) {
            int semicolon = contentTypeHeader.indexOf(';');
            if (semicolon != -1) {
                String remaining = contentTypeHeader.substring(semicolon).trim().toLowerCase();
                if (remaining.startsWith(";charset=")) {
                    encoding = remaining.substring(";charset=".length()).toLowerCase();
                }
                contentType = contentTypeHeader.substring(0, semicolon).trim();
            } else {
                contentType = contentTypeHeader.trim();
            }
            contentType = contentType.toLowerCase();
        }

        return new ContentTypeAndCharset(contentType, encoding);
    }

    private static String sanitize(String mimeType) {
        // https://www.rfc-editor.org/rfc/rfc8259.html#section-11
        // https://www.iana.org/assignments/media-types/application/json
        // NOT "text/json"
        for (String accepted : ACCEPTED_MIME_TYPES) {
            if (accepted.equalsIgnoreCase(mimeType)) {
                return accepted;
            }
        }
        return "application/json";
    }

    /**
     * Check that a callback matches a javascript function name. The argument must be not null
     *
     * @param pCallback callback to verify
     * @return true if valid, false otherwise
     */
    public static boolean isValidCallback(String pCallback) {
        Pattern validJavaScriptFunctionNamePattern =
            Pattern.compile("^[$A-Z_][0-9A-Z_$]*$", Pattern.CASE_INSENSITIVE);
        return validJavaScriptFunctionNamePattern.matcher(pCallback).matches();
    }

}
