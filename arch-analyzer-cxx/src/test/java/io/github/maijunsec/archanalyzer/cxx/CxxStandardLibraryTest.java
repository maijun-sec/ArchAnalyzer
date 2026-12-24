/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.cxx;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The test of a project that builds on the standard library.
 *
 * <p>The standard library is not part of the model of a project: a type of
 * it is not a type of the project, and a reference to one is not a reference
 * that went unresolved. A class that derives from a type of the standard
 * library therefore neither leaves a gap in the model nor brings the
 * standard library into it.
 *
 * <p>The library itself is stood in for by a header of the test, because the
 * machine that runs the tests has no standard library installed. The header
 * is put on the include path of the compile database, which is how a real
 * project reaches the library that it builds against.
 */
class CxxStandardLibraryTest {

    /** The stand in for the exception header of the standard library. */
    private static final String STANDARD_EXCEPTION = """
            #pragma once
            namespace std {
            class exception {
            public:
                virtual ~exception();
                virtual const char* what() const noexcept;
            };
            }
            """;

    /** The stand in for the vector header of the standard library. */
    private static final String STANDARD_VECTOR = """
            #pragma once
            namespace std {
            template <typename T>
            class vector {
            public:
                vector();
                ~vector();
                void push_back(const T& value);
            };
            }
            """;

    /** A base class of the project itself. */
    private static final String PROJECT_BASE = """
            #pragma once
            namespace proj {
            class base {
            public:
                virtual ~base();
                virtual int value() const = 0;
            };
            }
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include <exception>
            #include <vector>
            #include <base.h>

            using StdError = std::exception;
            using PBase = proj::base;

            class Direct : public std::exception {
            public:
                const char* what() const noexcept override { return "direct"; }
            };

            class Templated : public std::vector<int> {
            public:
                int count() const { return 0; }
            };

            class Aliased : public StdError {
            public:
                const char* what() const noexcept override { return "aliased"; }
            };

            class Derived : public proj::base {
            public:
                int value() const override { return 1; }
            };

            class AliasDerived : public PBase {
            public:
                int value() const override { return 2; }
            };

            int main() { return 0; }
            """;

    @TempDir
    Path project;

    private SystemModel model;

    @BeforeEach
    void writesTheProjectAndReadsIt() throws IOException {
        write("include/exception", STANDARD_EXCEPTION);
        write("include/vector", STANDARD_VECTOR);
        write("include/base.h", PROJECT_BASE);
        write("src/main.cpp", MAIN);
        writeCompileDatabase(false);

        model = parse();
    }

    /** Reads the project with the compile database that was written. */
    private SystemModel parse() {
        return new ClangFrontend().parse(new ParseRequest(
                List.of(project.resolve("src").toAbsolutePath()),
                List.of(),
                project.resolve("compile_commands.json").toAbsolutePath(),
                null,
                Set.of()));
    }

    @Test
    void keepsTheStandardLibraryOutOfTheModel() {
        assertTrue(model.typeByFqn("std::exception").isEmpty(),
                "the exception of the standard library is not a type of the project");
        assertTrue(model.typeByFqn("std::vector").isEmpty(),
                "the vector of the standard library is not a type of the project");
        assertTrue(model.types().stream().noneMatch(t -> t.fqn().startsWith("std::")),
                "the model holds no type of the standard library: "
                        + model.types().stream().map(TypeNode::fqn).toList());
        assertTrue(model.packages().stream().noneMatch(p -> p.fqn().equals("std")),
                "the standard library is not a package of the project: "
                        + model.packages().stream().map(p -> p.fqn()).toList());
    }

    @Test
    void findsEveryTypeThatTheProjectNames() {
        assertEquals(0, model.unresolvedReferences(),
                "the standard library is not a gap in the model");
        assertEquals(1.0, model.resolutionRatio(), 0.0001,
                "the model of the project is complete");
    }

    @Test
    void linksNoBaseClassOfTheStandardLibrary() {
        List<String> edges = inheritances();

        assertTrue(edges.stream().noneMatch(e -> e.contains("std::")),
                "no class of the project derives from a type of the standard library: " + edges);
        assertTrue(model.typeByFqn("Direct").orElseThrow().superTypes().isEmpty(),
                "the direct base class of the standard library is not a base class");
        assertTrue(model.typeByFqn("Templated").orElseThrow().superTypes().isEmpty(),
                "the template of the standard library is not a base class");
        assertTrue(model.typeByFqn("Aliased").orElseThrow().superTypes().isEmpty(),
                "the alias of a type of the standard library is not a base class");
    }

    @Test
    void linksTheBaseClassOfTheProject() {
        List<String> edges = inheritances();

        assertTrue(edges.contains("INHERIT Derived -> proj::base"),
                "the base class of the project is an edge of the model: " + edges);
        assertTrue(edges.contains("INHERIT AliasDerived -> proj::base"),
                "the alias of the base class of the project is an edge of the model: " + edges);
        assertTrue(model.typeByFqn("Derived").orElseThrow().superTypes().stream()
                        .anyMatch(t -> t.fqn().equals("proj::base")),
                "the derived class knows its base class");
        assertTrue(model.typeByFqn("AliasDerived").orElseThrow().superTypes().stream()
                        .anyMatch(t -> t.fqn().equals("proj::base")),
                "the class that derives from the alias knows its base class");
    }

    @Test
    void raisesNoRuleAgainstTheStandardLibrary() throws Exception {
        List<Rule> rules = RuleLoader.loadResource("/rules/cxx-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(model);

        assertTrue(result.flaws().stream().noneMatch(f -> f.entityFqn().startsWith("std")),
                "no rule is raised against the standard library: " + result.flaws());
    }

    /**
     * The test of a compile database that writes the include path together
     * with its flag.
     *
     * <p>A build that writes {@code -I<path>} is common, and the whole of
     * the argument is not a path that the file system knows. The analysis
     * must not break on it.
     */
    @Test
    void readsTheProjectWithTheIncludePathWrittenTogetherWithItsFlag() throws IOException {
        writeCompileDatabase(true);

        SystemModel model = parse();

        assertTrue(model.typeByFqn("proj::base").isPresent(),
                "the header of the project is found through the include path");
        assertTrue(model.typeByFqn("Direct").isPresent(),
                "the classes of the project are in the model");
        assertEquals(0, model.unresolvedReferences(),
                "every type that the project names is found in the model");
    }

    /** The inheritance edges of the model, as text. */
    private List<String> inheritances() {
        return model.relations().stream()
                .filter(r -> r.kind() == RelationKind.INHERIT)
                .map(CxxStandardLibraryTest::describe)
                .toList();
    }

    private static String describe(Relation relation) {
        return relation.kind() + " " + relation.source().fqn() + " -> " + relation.target().fqn();
    }

    private void write(String relative, String content) throws IOException {
        Path file = project.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>The source file and the include path are absolute, for the database
     * tells the parser which file it is about and where the headers of the
     * project and of the library it builds against are.
     *
     * @param joined whether the include path is written together with its
     *               flag, as {@code -I<path>}
     */
    private void writeCompileDatabase(boolean joined) throws IOException {
        Path source = project.resolve("src").resolve("main.cpp").toAbsolutePath();
        Path include = project.resolve("include").toAbsolutePath();

        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        ObjectNode entry = mapper.createObjectNode();
        entry.put("directory", project.toAbsolutePath().toString());
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("c++");
        arguments.add("-std=c++17");
        if (joined) {
            arguments.add("-I" + include.toString());
        } else {
            arguments.add("-I");
            arguments.add(include.toString());
        }
        arguments.add("-c");
        arguments.add(source.toString());
        entry.set("arguments", arguments);
        entry.put("file", source.toString());
        entries.add(entry);

        Files.writeString(project.resolve("compile_commands.json"),
                mapper.writerWithDefaultPrettyPrinter().writeValueAsString(entries),
                StandardCharsets.UTF_8);
    }
}
