package trajectorium.headless;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HeadlessOptionsTest {

    private static HeadlessOptions parse(String... args) throws HeadlessOptions.UsageException {
        return HeadlessOptions.parse(List.of(args));
    }

    private static String problems(String... args) {
        return assertThrows(HeadlessOptions.UsageException.class, () -> parse(args)).getMessage();
    }

    @Test
    void defaultsAreOneYearTextToConsole() throws Exception {
        HeadlessOptions o = parse("--headless", "--scene=preset:binary-star");

        assertEquals("preset:binary-star", o.scene());
        assertEquals(1.0, o.years(), 0.0);
        assertNull(o.steps());
        assertEquals(HeadlessOptions.Format.TXT, o.format());
        assertEquals("-", o.out());
    }

    @Test
    void parsesEveryOption() throws Exception {
        HeadlessOptions o = parse("--headless", "--scene=data/my.json", "--steps=500",
                "--format=XLSX", "--out=result.xlsx");

        assertEquals("data/my.json", o.scene());
        assertEquals(500L, o.steps());
        assertNull(o.years());
        assertEquals(HeadlessOptions.Format.XLSX, o.format());
        assertEquals("result.xlsx", o.out());
    }

    @Test
    void configurationKeysAndProfileAreNotErrors() {
        assertDoesNotThrow(() -> parse("--scene=a.json", "--view.scale=200", "--app.language=en", "--profile=demo"));
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        String message = problems("--years=abc", "--format=pdf", "--bogus=1", "stray");

        assertTrue(message.contains("Не задана сцена"), message);
        assertTrue(message.contains("--years"), message);
        assertTrue(message.contains("Неизвестный формат"), message);
        assertTrue(message.contains("--bogus"), message);
        assertTrue(message.contains("stray"), message);
    }

    @Test
    void yearsAndStepsExcludeEachOther() {
        assertTrue(problems("--scene=a.json", "--years=1", "--steps=10").contains("взаимоисключающие"));
    }

    @Test
    void binaryFormatsNeedAnOutputFile() throws Exception {
        assertTrue(problems("--scene=a.json", "--format=docx").contains("--out"));
        assertDoesNotThrow(() -> parse("--scene=a.json", "--format=docx", "--out=r.docx"));
        assertDoesNotThrow(() -> parse("--scene=a.json", "--format=scene"));
    }

    @Test
    void presetNamesAreValidatedAgainstPathTricks() {
        assertTrue(problems("--scene=preset:../secret").contains("пресета"));
        assertTrue(problems("--scene=preset:UPPER").contains("пресета"));
    }

    @Test
    void numbersAreLimited() {
        assertTrue(problems("--scene=a.json", "--steps=20000001").contains("--steps"));
        assertTrue(problems("--scene=a.json", "--steps=abc").contains("--steps"));
        assertTrue(problems("--scene=a.json", "--years=0").contains("--years"));
        assertTrue(problems("--scene=a.json", "--years=1e9").contains("--years"));
        assertTrue(problems("--scene=a.json", "--years=NaN").contains("--years"));
    }
}