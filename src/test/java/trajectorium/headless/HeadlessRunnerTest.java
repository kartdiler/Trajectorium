package trajectorium.headless;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import trajectorium.AppConfig;
import trajectorium.CelestialFactory;
import trajectorium.Simulation;
import trajectorium.i18n.I18n;
import trajectorium.io.SceneData;
import trajectorium.io.SceneMapper;
import trajectorium.io.SceneStorage;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class HeadlessRunnerTest {
    private static final double DT = 1.0 / 365.25;

    private record Outcome(int code, String out, String err) {}

    @BeforeEach
    void useRussian() { I18n.setLocale(I18n.RU); }

    @AfterEach
    void restoreRussian() { I18n.setLocale(I18n.RU); }

    private static Outcome run(String... args) throws Exception {
        List<String> list = new ArrayList<>(List.of("--headless"));
        list.addAll(List.of(args));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = HeadlessRunner.run(HeadlessOptions.parse(list), new AppConfig(new Properties()),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));

        return new Outcome(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static Simulation simulationOf(SceneData data) {
        Simulation sim = new Simulation(DT);
        SceneMapper.apply(data, sim, new CelestialFactory(sim, 100));
        sim.setSimulationSpeed(1.0);
        return sim;
    }

    @Test
    void textReportGoesToTheConsole() throws Exception {
        Outcome result = run("--scene=preset:binary-star", "--steps=10");

        assertEquals(HeadlessRunner.OK, result.code());
        assertTrue(result.out().contains(I18n.get("report.title")), result.out());
        assertTrue(result.out().contains("Star A"), result.out());
        assertEquals("", result.err());
    }

    @Test
    void csvFileIsWrittenAndRunsAreReproducible(@TempDir Path dir) throws Exception {
        Path first = dir.resolve("a.csv");
        Path second = dir.resolve("sub").resolve("b.csv");

        assertEquals(HeadlessRunner.OK, run("--scene=preset:binary-star", "--steps=200", "--format=csv", "--out=" + first).code());
        assertEquals(HeadlessRunner.OK, run("--scene=preset:binary-star", "--steps=200", "--format=csv", "--out=" + second).code());

        assertArrayEquals(Files.readAllBytes(first), Files.readAllBytes(second));      // один расчёт даёт те же байты
        List<String> lines = Files.readAllLines(first);
        assertEquals(4, lines.size());                                                // заголовок и три тела
        assertTrue(lines.get(0).startsWith("name,class,mass_msun"));
    }

    @Test
    void everyFileFormatCanBeProduced(@TempDir Path dir) throws Exception {
        for (String format : List.of("txt", "csv", "xlsx", "docx", "scene")) {
            Path file = dir.resolve("result." + format);
            assertEquals(HeadlessRunner.OK,
                    run("--scene=preset:binary-star", "--steps=5", "--format=" + format, "--out=" + file).code(), format);
            assertTrue(Files.size(file) > 0, format);
        }
    }

    @Test
    void sceneFormatWritesAValidCheckpoint(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("step1.json");

        run("--scene=preset:binary-star", "--steps=50", "--format=scene", "--out=" + file);

        assertEquals(3, SceneStorage.load(file).bodies().size());                     // проходит проверку сцены
        assertEquals(HeadlessRunner.OK, run("--scene=" + file, "--steps=10").code()); // и запускается дальше
    }

    @Test
    void resumingFromACheckpointGivesTheSameResultAsOneLongRun() throws Exception {
        SceneData start = SceneStorage.loadResource("/scenes/binary-star.json");

        Simulation straight = simulationOf(start);
        HeadlessRunner.simulate(straight, 200);

        Simulation firstHalf = simulationOf(start);
        HeadlessRunner.simulate(firstHalf, 100);
        Simulation resumed = simulationOf(SceneMapper.capture(firstHalf));
        HeadlessRunner.simulate(resumed, 100);

        for (int i = 0; i < straight.getBodies().size(); i++) {
            assertArrayEquals(straight.getBodies().get(i).getPos(), resumed.getBodies().get(i).getPos(), 1e-9);
        }
    }

    @Test
    void stepsAreExact() {
        Simulation sim = new Simulation(DT);
        new CelestialFactory(sim, 100);
        HeadlessRunner.simulate(sim, 100);
        assertEquals(100 * DT, sim.getTime(), 1e-12);
    }

    @Test
    void yearsAreConvertedToStepsWithAMinimumOfOne() throws Exception {
        HeadlessOptions year = HeadlessOptions.parse(List.of("--scene=a.json", "--years=1"));
        HeadlessOptions tiny = HeadlessOptions.parse(List.of("--scene=a.json", "--years=1e-9"));
        HeadlessOptions exact = HeadlessOptions.parse(List.of("--scene=a.json", "--steps=7"));

        assertEquals(365, HeadlessRunner.stepsFor(year, DT));
        assertEquals(1, HeadlessRunner.stepsFor(tiny, DT));
        assertEquals(7, HeadlessRunner.stepsFor(exact, DT));
    }

    @Test
    void missingOrBrokenSceneGivesExitCodeThree(@TempDir Path dir) throws Exception {
        Outcome missing = run("--scene=" + dir.resolve("nope.json"));
        assertEquals(HeadlessRunner.SCENE_ERROR, missing.code());
        assertTrue(missing.err().contains("Сцена не загружена"), missing.err());

        Path broken = dir.resolve("broken.json");
        Files.writeString(broken, "{ не json");
        assertEquals(HeadlessRunner.SCENE_ERROR, run("--scene=" + broken).code());

        assertEquals(HeadlessRunner.SCENE_ERROR, run("--scene=preset:ghost").code());
    }

    @Test
    void unwritableOutputGivesExitCodeFour(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("plain.txt");
        Files.writeString(file, "это файл");

        Outcome result = run("--scene=preset:binary-star", "--steps=5", "--format=csv", "--out=" + file.resolve("x.csv"));

        assertEquals(HeadlessRunner.OUTPUT_ERROR, result.code());
        assertTrue(result.err().contains("Результат не записан"), result.err());
    }

    @Test
    void tooManyStepsAreRefusedBeforeTheCalculationStarts() throws Exception {
        Outcome result = run("--scene=preset:binary-star", "--years=100000");

        assertEquals(HeadlessRunner.USAGE, result.code());                            // 100000 лет по суткам больше предела шагов
        assertTrue(result.err().contains("Слишком много шагов"), result.err());
    }
}