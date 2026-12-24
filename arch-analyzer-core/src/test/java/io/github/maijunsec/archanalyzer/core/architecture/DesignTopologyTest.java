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

package io.github.maijunsec.archanalyzer.core.architecture;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Severity;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The design a project declares, and what the code does against it.
 *
 * <p>The design says which layer may depend on which; the model says what
 * the code does. The tests pin down that the two are put side by side, that
 * a dependency the design does not allow is a finding, and that what the
 * design does not cover is said out loud.
 */
class DesignTopologyTest {

    private static final String DOMAIN = "domain";
    private static final String APPLICATION = "application";
    private static final String INFRA = "infrastructure";

    @Test
    @DisplayName("the packages of the model belong to the layer that claims them")
    void thePackagesBelongToTheLayerThatClaimsThem() {
        DesignTopology topology = DesignTopology.of(model(), design(List.of()));

        assertEquals(3, topology.layers().size(), "one node per layer");
        DesignTopology.LayerNode domain = layer(topology, DOMAIN);
        assertEquals(List.of("com.example.domain"), domain.packages(),
                "the package of the layer belongs to it");
        assertEquals(List.of("com.example.shared"), topology.outsidePackages(),
                "the package that belongs to no layer is named");
    }

    @Test
    @DisplayName("the order of the layers is the rule when the project names no dependency")
    void theOrderOfTheLayersIsTheRule() {
        DesignTopology topology = DesignTopology.of(model(), design(List.of()));

        assertTrue(dependency(topology, APPLICATION, DOMAIN).allowed(),
                "the application may use the domain");
        assertTrue(dependency(topology, INFRA, APPLICATION).allowed(),
                "the infrastructure may use the application");
        assertFalse(dependency(topology, DOMAIN, INFRA).allowed(),
                "the domain may not use the infrastructure");
        assertEquals(1, topology.violations().size(), "one dependency is not allowed");
    }

    @Test
    @DisplayName("the dependencies the project names are the allowed ones")
    void theDependenciesTheProjectNamesAreTheAllowedOnes() {
        DesignTopology topology = DesignTopology.of(model(),
                design(List.of(new ArchitectureConfig.Allowed(DOMAIN, INFRA))));

        assertTrue(dependency(topology, DOMAIN, INFRA).allowed(),
                "the project allows the dependency, so it is allowed");
        assertFalse(dependency(topology, APPLICATION, DOMAIN).allowed(),
                "a project that names the allowed dependencies allows only those");
        assertEquals(2, topology.violations().size(),
                "the two dependencies that were not named are not allowed");
    }

    @Test
    @DisplayName("the dependencies between the layers come from the relations of the model")
    void theDependenciesComeFromTheRelations() {
        DesignTopology topology = DesignTopology.of(model(), design(List.of()));

        DesignTopology.Dependency dependency = dependency(topology, APPLICATION, DOMAIN);
        assertEquals(1, dependency.weight(), "one relation is behind the dependency");
        assertTrue(dependency.kinds().containsKey(RelationKind.CALL),
                "the relation is a call");
    }

    @Test
    @DisplayName("a dependency the design does not allow is a finding")
    void aDependencyTheDesignDoesNotAllowIsAFinding() {
        AnalysisResult result = new Analyzer(List.of(),
                io.github.maijunsec.archanalyzer.core.quality.QualityModel.defaults(),
                Analyzer.defaultMetrics(),
                new ArchitectureConfig(ArchitectureConfig.CyclicDependencies.defaults(),
                        design(List.of()), List.of(), List.of()),
                io.github.maijunsec.archanalyzer.core.detection.Baseline.empty()).analyze(model());

        FlawInstance violation = null;
        for (FlawInstance flaw : result.flaws()) {
            if ("DESIGN_VIOLATION".equals(flaw.flawId())) {
                violation = flaw;
            }
        }
        assertTrue(violation != null, "the violation of the design is reported");
        assertEquals(DOMAIN + " -> " + INFRA, violation.location(),
                "the finding names the layers");
        assertEquals(Severity.HIGH, violation.severity(),
                "the finding has the severity of the design");
    }

    @Test
    @DisplayName("a project that declares no design has nothing to report")
    void aProjectThatDeclaresNoDesignHasNothingToReport() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());

        for (FlawInstance flaw : result.flaws()) {
            assertFalse("DESIGN_VIOLATION".equals(flaw.flawId()),
                    "a run without a design reports no violation of a design");
        }
    }

    @Test
    @DisplayName("the declaration of the design is read from the architecture file")
    void theDeclarationIsReadFromTheArchitectureFile() {
        String yaml = """
                architecture:
                  design:
                    enabled: true
                    severity: MEDIUM
                    score: 2.5
                    layers:
                      - name: domain
                        packages:
                          - com.example.domain
                      - name: application
                        packages:
                          - com.example.application
                    allowed:
                      - from: application
                        to: domain
                """;

        ArchitectureConfig config = ArchitectureConfig.load(new StringReader(yaml));

        ArchitectureConfig.Design design = config.design();
        assertTrue(design.enabled(), "the design is checked");
        assertEquals(Severity.MEDIUM, design.severity(), "the severity is read");
        assertEquals(2.5, design.score(), "the score is read");
        assertEquals(2, design.layers().size(), "the layers are read");
        assertEquals(List.of("com.example.domain"), design.layers().get(0).packages(),
                "the packages of a layer are read");
        assertEquals(1, design.allowed().size(), "the allowed dependencies are read");
        assertEquals(APPLICATION, design.allowed().get(0).from(), "the pair is read");
    }

    @Test
    @DisplayName("a layer that is declared twice is refused")
    void aLayerThatIsDeclaredTwiceIsRefused() {
        String yaml = """
                architecture:
                  design:
                    layers:
                      - name: domain
                      - name: domain
                """;

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> ArchitectureConfig.load(new StringReader(yaml)));

        assertTrue(refused.getMessage().contains("domain"),
                "the message names the layer that is declared twice: "
                        + refused.getMessage());
    }

    // ---- the fixtures -------------------------------------------------------

    /** The design of the three layers, with the dependencies it allows. */
    private static ArchitectureConfig.Design design(
            List<ArchitectureConfig.Allowed> allowed) {
        return new ArchitectureConfig.Design(true, Severity.HIGH, 3.0,
                List.of(
                        new ArchitectureConfig.Layer(DOMAIN, List.of("com.example.domain")),
                        new ArchitectureConfig.Layer(APPLICATION,
                                List.of("com.example.application")),
                        new ArchitectureConfig.Layer(INFRA, List.of("com.example.infra"))),
                allowed);
    }

    /** The layer of the given name. */
    private static DesignTopology.LayerNode layer(DesignTopology topology, String name) {
        for (DesignTopology.LayerNode layer : topology.layers()) {
            if (layer.name().equals(name)) {
                return layer;
            }
        }
        throw new AssertionError("the design has no layer " + name);
    }

    /** The dependency between the two given layers. */
    private static DesignTopology.Dependency dependency(DesignTopology topology,
                                                       String from,
                                                       String to) {
        for (DesignTopology.Dependency dependency : topology.dependencies()) {
            if (dependency.from().equals(from) && dependency.to().equals(to)) {
                return dependency;
            }
        }
        throw new AssertionError("the design has no dependency " + from + " -> " + to);
    }

    /** Four packages, of which three are layers of the design. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("design-fixture", "java", CommentStyle.C_LIKE);
        TypeNode domain = type(model, "com.example.domain", "Domain");
        TypeNode application = type(model, "com.example.application", "Application");
        TypeNode infra = type(model, "com.example.infra", "Infra");
        type(model, "com.example.shared", "Shared");
        model.addRelation(new Relation(RelationKind.CALL, application, domain));
        model.addRelation(new Relation(RelationKind.REFER, infra, application));
        model.addRelation(new Relation(RelationKind.REFER, domain, infra));
        return model;
    }

    /** A type in a package of its own. */
    private static TypeNode type(SystemModel model, String fqn, String name) {
        PackageNode pkg = new PackageNode(fqn, fqn.substring(fqn.lastIndexOf('.') + 1),
                PackageNode.Kind.PACKAGE, null, fqn + "/" + name + ".java", 1, 40);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, pkg.sourceFile(), 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, pkg.sourceFile(), 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
