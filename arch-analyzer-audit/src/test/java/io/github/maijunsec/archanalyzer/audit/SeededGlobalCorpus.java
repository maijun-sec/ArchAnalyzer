package io.github.maijunsec.archanalyzer.audit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A corpus of one more rule, the one that Java cannot have.
 *
 * <p>The rule Global Data Access needs a global variable, and Java has none:
 * a static field belongs to its type, not to the program. The rule is
 * therefore measured on a corpus of Python, where a variable of a module is
 * a global of that module.
 *
 * <p>The corpus holds one defect and nothing else: a type that reads the
 * global of another module.
 */
final class SeededGlobalCorpus {

    /** The truth: the rule and the entities it has to report. */
    private final Map<String, Set<String>> truth = new LinkedHashMap<>();

    /** The root of the corpus. */
    private final Path root;

    SeededGlobalCorpus(Path root) {
        this.root = root;
    }

    /** The truth of the corpus: the rule and the entities it has to report. */
    Map<String, Set<String>> truth() {
        return truth;
    }

    /** Writes the corpus. */
    void write() throws IOException {
        write("seed/provider/state.py", List.of(
                "\"\"\"The module that owns the global variable.\"\"\"",
                "",
                "COUNTER = 0",
                ""));
        write("seed/consumer/reader.py", List.of(
                "\"\"\"The module that reaches into the global state of another module.\"\"\"",
                "",
                "from seed.provider.state import COUNTER",
                "",
                "",
                "class Reader:",
                "    \"\"\"The type that reads the global of the other module.\"\"\"",
                "",
                "    def read(self) -> int:",
                "        \"\"\"The read of the global.\"\"\"",
                "        return COUNTER",
                ""));
        truth.computeIfAbsent("GLOBAL_DATA_ACCESS", key -> new LinkedHashSet<>())
                .add("seed.consumer.Reader");
    }

    /** Writes a file of the corpus. */
    private void write(String path, List<String> lines) throws IOException {
        Path target = root.resolve(path);
        Files.createDirectories(target.getParent());
        Files.write(target, lines, StandardCharsets.UTF_8);
    }
}
