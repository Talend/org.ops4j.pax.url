package org.ops4j.pax.url.mvn.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Properties;
import java.util.UUID;

import org.apache.maven.settings.Profile;
import org.apache.maven.settings.Repository;
import org.apache.maven.settings.Settings;
import org.junit.Test;
import org.ops4j.pax.url.mvn.internal.config.MavenConfigurationImpl;
import org.ops4j.util.property.PropertiesPropertyResolver;

/**
 * DPE-4867: credentials embedded in a remote repository URL must not show up in resolution errors.
 */
public class MaskCredentialsTest {

    private static final String PASSWORD = "Talend123";

    @Test
    public void masksUserAndPasswordInUrls() {
        assertEquals("[a in tesb.release (http://***@localhost:8081/repository/releases/), b]",
                AetherBasedResolver.maskCredentials(
                        "[a in tesb.release (http://admin:" + PASSWORD + "@localhost:8081/repository/releases/), b]"));
    }

    @Test
    public void leavesOtherTextUntouched() {
        assertEquals("http://localhost:8081/repo/ and foo@bar.com",
                AetherBasedResolver.maskCredentials("http://localhost:8081/repo/ and foo@bar.com"));
        assertNull(AetherBasedResolver.maskCredentials(null));
    }

    @Test
    public void resolutionErrorDoesNotLeakPassword() throws Exception {
        Properties properties = new Properties();
        properties.setProperty("pid.localRepository", "target/" + UUID.randomUUID());
        properties.setProperty("pid.globalChecksumPolicy", "ignore");
        properties.setProperty("pid.timeout", "1000");
        properties.setProperty("pid.connection.retryCount", "0");
        MavenConfigurationImpl configuration =
                new MavenConfigurationImpl(new PropertiesPropertyResolver(properties), "pid");

        Settings settings = new Settings();
        Profile profile = new Profile();
        profile.setId("default");
        Repository repo = new Repository();
        repo.setId("secured");
        // nothing listens on port 1: the repository is unreachable and is listed in the error
        repo.setUrl("http://admin:" + PASSWORD + "@localhost:1/repository");
        profile.addRepository(repo);
        settings.addProfile(profile);
        settings.addActiveProfile("default");
        configuration.setSettings(settings);

        AetherBasedResolver resolver = new AetherBasedResolver(configuration);
        try {
            resolver.resolve("org.ops4j.pax.web", "pax-web-api", "", "jar", "1");
            fail("Resolution should fail");
        } catch (IOException e) {
            StringWriter trace = new StringWriter();
            e.printStackTrace(new PrintWriter(trace));
            assertTrue("repository should still be reported", e.getMessage().contains("secured"));
            assertFalse("message leaks password: " + e.getMessage(), e.getMessage().contains(PASSWORD));
            assertFalse("stack trace leaks password: " + trace, trace.toString().contains(PASSWORD));
        } finally {
            resolver.close();
        }
    }
}
