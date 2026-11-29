package trajectorium;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class AppInfoTest {

    @Test
    void missingEmptyOrUnfilteredVersionBecomesDev() {
        assertEquals("dev", AppInfo.clean(null));
        assertEquals("dev", AppInfo.clean(""));
        assertEquals("dev", AppInfo.clean("   "));
        assertEquals("dev", AppInfo.clean("${project.version}"));
    }

    @Test
    void realVersionIsKeptWithoutSpaces() {
        assertEquals("1.2.3", AppInfo.clean(" 1.2.3 "));
        assertEquals("1.2.3-SNAPSHOT", AppInfo.clean("1.2.3-SNAPSHOT"));
    }

    @Test
    void versionLooksLikeAVersionOrIsDev() {
        String version = AppInfo.version();
        assertTrue(version.equals("dev") || version.matches("\\d+\\.\\d+\\.\\d+(-[\\w.]+)?"), version);
    }

    @Test
    void versionComesFromThePomAndNowhereElse() {
        String expected = System.getProperty("expected.app.version");
        assumeTrue(expected != null && !AppInfo.version().equals("dev"),
                "запуск без Maven: ресурсы без подстановки версии");

        assertEquals(expected, AppInfo.version());
    }

    @Test
    void buildTimeIsADashOrAnIsoTimestamp() {
        String built = AppInfo.builtAt();
        assertTrue(built.equals("-") || built.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"), built);
    }

    @Test
    void descriptionHasNameVersionAndJava() {
        String text = AppInfo.describe();
        assertTrue(text.startsWith("Trajectorium "), text);
        assertTrue(text.contains(AppInfo.version()), text);
        assertTrue(text.contains(System.getProperty("java.version")), text);
    }
}