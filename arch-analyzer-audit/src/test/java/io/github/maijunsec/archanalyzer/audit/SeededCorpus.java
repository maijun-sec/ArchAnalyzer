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
 * A corpus whose defects are known because they were planted.
 *
 * <p>Every defect of the corpus was planted on purpose, and the truth says
 * which rule has to report which entity. An entity the truth does not name
 * is healthy, so a rule that reports it is wrong.
 *
 * <p>The packages of the corpus do not depend on each other, with the
 * exception of the packages of the package scope, which hold one dependency
 * chain on purpose. A rule that reports an entity of a package that holds
 * no defect of its own is wrong as well.
 */
final class SeededCorpus {

    /** The truth: the rule and the entities it has to report. */
    private final Map<String, Set<String>> truth = new LinkedHashMap<>();

    /** The root of the corpus. */
    private final Path root;

    SeededCorpus(Path root) {
        this.root = root;
    }

    /** The truth of the corpus: the rule and the entities it has to report. */
    Map<String, Set<String>> truth() {
        return truth;
    }

    /** Writes the corpus. */
    void write() throws IOException {
        healthy();
        SeededMethodScope.write(this);
        SeededTypeScope.write(this);
        SeededPackageScope.write(this);
    }

    // ---- the helpers ------------------------------------------------------

    /** Records that the rule has to report the entity. */
    void expect(String rule, String entity) {
        truth.computeIfAbsent(rule, key -> new LinkedHashSet<>()).add(entity);
    }

    /**
     * Records that the rule has to report the method of the type.
     *
     * <p>The name of a member carries the types of its parameters, so the
     * expectation names them one by one.
     */
    void expectMethod(String rule, String typeFqn, String method, String... parameterTypes) {
        expect(rule, typeFqn + "." + method + "(" + String.join(",", parameterTypes) + ")");
    }

    /** Records that the rule has to report the type. */
    void expectType(String rule, String typeFqn) {
        expect(rule, typeFqn);
    }

    /** Records that the rule has to report the package. */
    void expectPackage(String rule, String packageFqn) {
        expect(rule, packageFqn);
    }

    /** Writes a file of a package. */
    void write(String packageName, String fileName, List<String> lines) throws IOException {
        Path directory = root.resolve(packageName.replace('.', '/'));
        Files.createDirectories(directory);
        List<String> body = new ArrayList<>();
        body.add("package " + packageName + ";");
        body.add("");
        body.addAll(lines);
        Files.write(directory.resolve(fileName + ".java"), body, StandardCharsets.UTF_8);
    }

    /** Writes a class of a package. */
    void write(String packageName, String className, String... lines) throws IOException {
        write(packageName, className, List.of(lines));
    }
    // ---- the healthy part -------------------------------------------------

    /**
     * The part of the corpus that holds no defect: a type with two
     * attributes and two methods that read its own data.
     */
    private void healthy() throws IOException {
        write("seed.clean", "Clean",
                "/** A type with two attributes and two methods. */",
                "public class Clean {",
                "",
                "    /** The first attribute. */",
                "    private int first;",
                "",
                "    /** The second attribute. */",
                "    private int second;",
                "",
                "    /** The first method. */",
                "    public int add(int amount) {",
                "        return first + amount;",
                "    }",
                "",
                "    /** The second method. */",
                "    public int total() {",
                "        return first + second;",
                "    }",
                "}");
    }
}
