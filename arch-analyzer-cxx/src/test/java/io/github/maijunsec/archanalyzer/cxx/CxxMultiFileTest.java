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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The test of a project that is spread over several files.
 *
 * <p>A C or C++ program is read in translation units, and the same header is
 * seen by every unit that includes it. The frontend has to put those reports
 * back together: a type that is declared in a header and defined in a source
 * file is one type, and its code is counted once.
 *
 * <p>The test also covers the free functions, the ones that belong to a file
 * rather than to a type. They are part of the code of the project, and a tool
 * that leaves them out would report a fraction of the system.
 */
class CxxMultiFileTest {

    private SystemModel parse() {
        return new ClangFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", "multi"))));
    }

    @Test
    void mergesTheTypesThatSeveralFilesShare() {
        SystemModel model = parse();

        assertEquals(3, model.types().size(),
                "the project declares Shape, Circle and Point");
        assertEquals(2, model.packages().size(),
                "the project has an include directory and a source directory");

        TypeNode shape = model.typeByFqn("Shape").orElseThrow();
        TypeNode circle = model.typeByFqn("Circle").orElseThrow();

        assertEquals(1, shape.members().stream()
                        .filter(m -> m.simpleName().equals("area")).count(),
                "the method that a header declares and a source file defines is one method");

        BehaviouralNode area = shape.memberByFqn("Shape::area(0)");
        assertNotNull(area, "the method of the header is in the model");
        assertEquals(3, area.loc(),
                "the size of the method is the size of its definition, not of its declaration");
        assertEquals(3, area.nloc(), "the code lines of the method are those of its definition");

        assertEquals(2, circle.members().size(), "the derived class holds a constructor and a method");
        assertTrue(circle.superTypes().stream().anyMatch(t -> t.fqn().equals("Shape")),
                "the derived class knows its base class");
    }

    @Test
    void keepsTheFreeFunctionsInTheModel() {
        SystemModel model = parse();

        List<BehaviouralNode> freeFunctions = model.packages().stream()
                .flatMap(pkg -> pkg.members().stream())
                .toList();

        assertEquals(2, freeFunctions.size(),
                "the project holds the free function total and the function main");
        assertTrue(freeFunctions.stream().anyMatch(m -> m.simpleName().equals("total")),
                "the free function total is in the model");
        assertTrue(freeFunctions.stream().anyMatch(m -> m.simpleName().equals("main")),
                "the function main is in the model");
        for (BehaviouralNode function : freeFunctions) {
            assertNull(function.owner(), "a free function belongs to no type");
            assertNotNull(function.owningPackage(), "a free function belongs to a package");
        }
    }

    @Test
    void linksTheEntitiesOfTheProject() {
        SystemModel model = parse();

        Set<String> edges = model.relations().stream()
                .map(r -> r.kind() + " " + r.source().fqn() + " -> " + r.target().fqn())
                .collect(Collectors.toSet());

        assertTrue(edges.contains("INHERIT Circle -> Shape"),
                "the base class is an edge of the model: " + edges);
        assertTrue(edges.stream().anyMatch(e -> e.startsWith("CALL main(0) -> Circle::Circle")),
                "the call of the constructor is an edge of the model: " + edges);
        assertTrue(edges.contains("REFER total(2) -> Point"),
                "the type of a parameter is an edge of the model: " + edges);
        assertTrue(edges.stream().anyMatch(e -> e.startsWith("ACCESS total(2) -> Point::")),
                "the read of a field is an edge of the model: " + edges);
    }

    @Test
    void countsTheWholeProjectInThePyramid() throws Exception {
        SystemModel model = parse();
        List<Rule> rules = RuleLoader.loadResource("/rules/cxx-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(model);

        assertEquals(7, result.pyramid().methods(),
                "the project holds five members and two free functions");
        assertEquals(2, result.pyramid().freeFunctions(),
                "the project holds two free functions");
        assertEquals(20, result.pyramid().linesOfCode(),
                "the lines of the project, the declarations counted once");

        assertTrue(result.metrics().containsKey("total(2)"),
                "the free function takes part in the metrics: " + result.metrics().keySet());
        assertTrue(result.metrics().containsKey("main(0)"),
                "the function main takes part in the metrics");

        Map<String, Double> system = result.metrics().get(model.name());
        assertNotNull(system, "the system holds its own metrics");
        assertEquals(20.0, system.get("SYS_LOC"), 0.001);
        assertEquals(2.0, system.get("SYS_FREE_FUNCTIONS"), 0.001);
        assertEquals(7.0, system.get("SYS_METHODS"), 0.001);

        assertTrue(model.totalReferences() > 0,
                "the frontend counts the type references it looked for");
        assertEquals(0, model.unresolvedReferences(),
                "every type of the project is found in the model");
    }
}
