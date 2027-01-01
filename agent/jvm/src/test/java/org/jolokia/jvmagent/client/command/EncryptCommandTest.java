package org.jolokia.jvmagent.client.command;

import org.jolokia.jvmagent.client.util.OptionsAndArgs;
import org.jolokia.server.core.util.JolokiaCipher;
import org.testng.SkipException;
import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.expectThrows;

/**
 * @author nevenr
 * @since  18/09/2015
 */
public class EncryptCommandTest {

    static class JCPPTest implements JolokiaCipher.KeyHolder {
        @Override
        public String getKey() {
            return "changeit";
        }
    }

    @Test
    public void testEncryptDecrypt() throws Exception {
        String passwd = "test 123";

        JCPPTest keyHolder = new JCPPTest();

        EncryptCommand ec = new EncryptCommand(keyHolder);
        OptionsAndArgs oaa = new OptionsAndArgs(CommandDispatcher.getAvailableCommands(),"encrypt", passwd);
        PrintStream original = System.out;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        System.setOut(new PrintStream(baos));
        ec.execute(oaa, null, null);
        System.setOut(original);

        Matcher matcher = Pattern.compile("^\\[\\[(.*)]]").matcher(baos.toString());
        matcher.find();
        String encrypted = matcher.group(1);

        JolokiaCipher jolokiaCipher = new JolokiaCipher(keyHolder);
        String decrypted = jolokiaCipher.decrypt(encrypted);
        assertEquals(decrypted,passwd);
    }

    @Test
    public void testNoPasswordOnClosedStdin() {
        if (System.console() != null) {
            throw new SkipException("The password would be read from the console, not from System.in");
        }
        EncryptCommand ec = new EncryptCommand(new JCPPTest());
        OptionsAndArgs oaa = new OptionsAndArgs(CommandDispatcher.getAvailableCommands(), "encrypt");
        InputStream original = System.in;
        System.setIn(new ByteArrayInputStream(new byte[0]));
        try {
            IllegalArgumentException exp = expectThrows(IllegalArgumentException.class, () -> ec.execute(oaa, null, null));
            assertEquals(exp.getMessage(), "No password given as argument or on standard input");
        } finally {
            System.setIn(original);
        }
    }

}
