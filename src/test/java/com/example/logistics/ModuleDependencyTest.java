package com.example.logistics;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Mỗi module chỉ được gọi module đứng trước nó, nên không thể có phụ thuộc vòng. */
class ModuleDependencyTest {
    private static final Path ROOT = Path.of("src/main/java/com/example/logistics");
    private static final Pattern IMPORT = Pattern.compile("import (?:static )?com\\.example\\.logistics\\.(\\w+)\\.");
    private static final List<String> ORDER = List.of("entities", "common", "auth", "location", "fleet", "tracking",
            "pricing", "sender", "order", "trip", "complaint", "accountant", "admin");

    @Test
    void modulesOnlyDependOnTheOnesBeforeThem() throws IOException {
        TreeSet<String> wrong = new TreeSet<>();
        try (Stream<Path> files = Files.walk(ROOT)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Path inside = ROOT.relativize(file);
                if (inside.getNameCount() == 1) continue;
                String module = inside.getName(0).toString();
                assertThat(ORDER).as("add the new module to ORDER").contains(module);
                Matcher m = IMPORT.matcher(Files.readString(file));
                while (m.find()) {
                    if (ORDER.indexOf(m.group(1)) > ORDER.indexOf(module)) wrong.add(module + " -> " + m.group(1) + " in " + inside);
                }
            }
        }
        assertThat(wrong).isEmpty();
    }
}
