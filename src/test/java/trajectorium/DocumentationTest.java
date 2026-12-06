package trajectorium;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class DocumentationTest {

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    @Test
    void configurationDocumentListsExactlyTheKnownKeys() throws IOException {
        String doc = read(Path.of("docs/CONFIGURATION.md"));
        int start = doc.indexOf("## Параметры");
        assertTrue(start >= 0, "в docs/CONFIGURATION.md нет раздела «Параметры»");
        int end = doc.indexOf("\n## ", start + 5);
        String section = end < 0 ? doc.substring(start) : doc.substring(start, end);

        Matcher m = Pattern.compile("(?m)^\\|\\s*`([a-z]+\\.[A-Za-z]+)`\\s*\\|").matcher(section);
        Set<String> documented = new TreeSet<>();
        while (m.find()) documented.add(m.group(1));

        assertEquals(new TreeSet<>(AppConfig.KNOWN_KEYS), documented,
                "ключи в таблице docs/CONFIGURATION.md расходятся с AppConfig.KNOWN_KEYS");
        for (String key : AppConfig.KNOWN_KEYS) {
            assertTrue(section.contains("`" + ConfigLoader.envName(key) + "`"),
                    "в документе нет переменной окружения для " + key);
        }
    }

    @Test
    void changelogHasAnEntryForTheCurrentVersion() throws IOException {
        String version = System.getProperty("expected.app.version");
        assumeTrue(version != null, "версия не передана (запуск без Maven)");
        String changelog = read(Path.of("CHANGELOG.md"));

        if (version.endsWith("-SNAPSHOT")) {
            assertTrue(changelog.contains("## [Unreleased]"), "в CHANGELOG.md нет раздела [Unreleased]");
        } else {
            assertTrue(changelog.contains("## [" + version + "]"), "в CHANGELOG.md нет раздела [" + version + "]");
        }
    }

    @Test
    void relativeLinksInDocumentsPointToExistingFiles() throws IOException {
        List<Path> documents = new ArrayList<>(List.of(
                Path.of("README.md"), Path.of("CONTRIBUTING.md"), Path.of("CHANGELOG.md"),
                Path.of("THIRD-PARTY-NOTICES.md")));
        try (Stream<Path> docs = Files.list(Path.of("docs"))) {
            docs.filter(p -> p.toString().endsWith(".md")).forEach(documents::add);
        }

        Pattern link = Pattern.compile("\\]\\(([^)\\s]+)\\)");
        List<String> broken = new ArrayList<>();
        for (Path doc : documents) {
            Matcher m = link.matcher(read(doc));
            while (m.find()) {
                String target = m.group(1);
                boolean external = target.matches("(?i)^(https?:|mailto:|#).*");
                boolean image = target.matches("(?i).*\\.(png|jpe?g|gif|svg)$");
                if (external || image) continue;

                String file = target.contains("#") ? target.substring(0, target.indexOf('#')) : target;
                Path resolved = doc.getParent() == null ? Path.of(file) : doc.getParent().resolve(file);
                if (!Files.exists(resolved)) broken.add(doc + " -> " + target);
            }
        }
        assertTrue(broken.isEmpty(), "ссылки на несуществующие файлы: " + broken);
    }

    @Test
    void everySourcePackageHasAPackageInfo() throws IOException {
        Path src = Path.of("src/main/java");
        List<Path> directories;
        try (Stream<Path> walk = Files.walk(src)) {
            directories = walk.filter(Files::isDirectory).toList();
        }

        List<String> missing = new ArrayList<>();
        for (Path dir : directories) {
            boolean hasJava;
            try (Stream<Path> files = Files.list(dir)) {
                hasJava = files.anyMatch(f -> f.toString().endsWith(".java"));
            }
            if (hasJava && !Files.exists(dir.resolve("package-info.java"))) {
                missing.add(src.relativize(dir).toString());
            }
        }
        assertTrue(missing.isEmpty(), "нет package-info.java в пакетах: " + missing);
    }

    @Test
    void publicInterfacesHaveJavadoc() throws IOException {
        List<Path> sources;
        try (Stream<Path> walk = Files.walk(Path.of("src/main/java"))) {
            sources = walk.filter(p -> p.toString().endsWith(".java")).toList();
        }

        Pattern declaration = Pattern.compile("(?m)^public interface \\w+");
        List<String> undocumented = new ArrayList<>();
        for (Path file : sources) {
            String text = read(file);
            Matcher m = declaration.matcher(text);
            if (!m.find()) continue;

            String before = text.substring(0, m.start()).replaceAll("(?s)(@\\w+(\\([^)]*\\))?\\s*)+$", "").stripTrailing();
            if (!before.endsWith("*/")) undocumented.add(file.getFileName().toString());
        }
        assertTrue(undocumented.isEmpty(), "публичные интерфейсы без Javadoc: " + undocumented);
    }
}