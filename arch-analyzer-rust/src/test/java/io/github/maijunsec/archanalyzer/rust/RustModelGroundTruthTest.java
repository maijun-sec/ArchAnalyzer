/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without restriction the rights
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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the Rust frontend.
 *
 * <p>The expectations of this test are written by hand, from the sample
 * program and from the definitions of the metrics, and not copied from the
 * output of the frontend. The document of the measures is the one of the
 * core, see docs/en/metric-definitions.md.
 */
class RustModelGroundTruthTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "simple");

    /** The model of the sample program. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    void theModulesAreThePackagesOfTheModel() {
        SystemModel model = model();
        Set<String> packages = new LinkedHashSet<>();
        for (PackageNode pkg : model.packages()) {
            packages.add(pkg.fqn());
        }
        // The crate root is the module of the file main.rs, and helpers.rs
        // is the module helpers of the crate root.
        assertEquals(Set.of("simple", "simple.helpers"), packages);

        // The use declaration of the crate root is a dependency of the
        // package on the package of the module it names.
        PackageNode root = model.packageByFqn("simple").orElseThrow();
        assertEquals(Set.of("simple.helpers"), root.outgoingTargets());
        PackageNode helpers = model.packageByFqn("simple.helpers").orElseThrow();
        assertEquals(Set.of("simple"), helpers.incomingSources());
    }

    @Test
    void theTypesAreTheOnesOfTheSample() {
        SystemModel model = model();
        Map<String, TypeKind> kinds = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            kinds.put(type.fqn(), type.kind());
        }
        // A structure, an enumeration and a trait in the crate root, a
        // generic structure in the crate root, and a union in the other
        // module.
        assertEquals(Map.of(
                "simple.Point", TypeKind.STRUCT,
                "simple.State", TypeKind.ENUM,
                "simple.Startable", TypeKind.INTERFACE,
                "simple.Stack", TypeKind.STRUCT,
                "simple.helpers.Value", TypeKind.UNION), kinds);

        // The name of a generic type is the name it is written with: the
        // type parameters are not part of the name of the type.
        assertNotNull(model.typeByFqn("simple.Stack").orElseThrow());
        assertTrue(model.typeByFqn("simple.Stack<T>").isEmpty());

        // The fields of the structures are the attributes of their type.
        // The two fields of the structure and the constant of its
        // implementation are the attributes of the type.
        assertEquals(Set.of("x", "y", "ORIGIN_X"),
                namesOf(model.typeByFqn("simple.Point").orElseThrow().fields()));
        assertEquals(Set.of("items"),
                namesOf(model.typeByFqn("simple.Stack").orElseThrow().fields()));
        assertEquals(Set.of("number", "flag"),
                namesOf(model.typeByFqn("simple.helpers.Value").orElseThrow().fields()));
    }

    @Test
    void theMembersAreTheFunctionsOfTheSample() {
        SystemModel model = model();
        Set<String> members = new LinkedHashSet<>();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                members.add(member.fqn());
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                members.add(member.fqn());
            }
        }
        // The free functions of the crate root, the macros among them: the
        // receiver of a method is not a parameter, so the arity of a method
        // counts the other parameters only.
        assertEquals(Set.of(
                "simple.countdown(1)",
                "simple.size_of(1)",
                "simple.value_or_zero(1)",
                "simple.entries(1)",
                "simple.twice_a(1)",
                "simple.twice_b(1)",
                "simple.hello(0)",
                "simple.starts(0)",
                "simple.grade(1)",
                "simple.digits(1)",
                "simple.contains(2)",
                "simple.out_of_range(1)",
                "simple.digital_root(1)",
                "simple.twice_with_a_macro(1)",
                "simple.join(0)",
                "simple.double(0)",
                "simple.Point.new(2)",
                "simple.Point.norm(0)",
                "simple.Point.start(0)",
                "simple.Startable.start(0)",
                "simple.Startable.stop(0)",
                "simple.Stack.push(1)",
                "simple.Stack.len(0)",
                "simple.helpers.greeting(1)"), members);
    }

    @Test
    void theImplementationOfATraitIsAnEdge() {
        SystemModel model = model();
        TypeNode point = model.typeByFqn("simple.Point").orElseThrow();
        TypeNode startable = model.typeByFqn("simple.Startable").orElseThrow();

        // A trait is a promise and not an ancestor: the edge is the one of
        // the implementation of the trait, and the tree of the classes is
        // left alone.
        assertEquals(Set.of(startable), point.superTypes());
        assertEquals(Set.of(point), startable.subTypes());

        // The methods of the trait are the members of the trait, and the
        // methods of the implementation are the members of the type.
        assertEquals(Set.of("simple.Startable.start(0)", "simple.Startable.stop(0)"),
                namesOfMembers(startable));
        assertTrue(namesOfMembers(point).contains("simple.Point.start(0)"));
    }

    @Test
    void theGlobalsAreTheVariablesOfTheModules() {
        SystemModel model = model();
        PackageNode root = model.packageByFqn("simple").orElseThrow();
        Set<String> globals = new LinkedHashSet<>();
        for (StructuralNode field : root.fields()) {
            globals.add(field.fqn());
        }
        // The static of the crate root is a global variable of its module.
        assertEquals(Set.of("simple.STARTS"), globals);
        assertTrue(model.typeByFqn("simple.Point").orElseThrow()
                .fields().stream().anyMatch(f -> f.fqn().equals("simple.Point.ORIGIN_X")));
    }

    @Test
    void theComplexityIsTheNumberOfTheDecisionPoints() {
        SystemModel model = model();
        Map<String, Integer> complexity = new LinkedHashMap<>();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                complexity.put(member.fqn(), member.cyclomaticComplexity());
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                complexity.put(member.fqn(), member.cyclomaticComplexity());
            }
        }
        // The complexity is one plus the number of the decision points:
        // an if is one, an else if is one more, an else is none, a match is
        // the number of its arms, a loop is one, and the short circuit
        // operators are one each.
        assertEquals(Map.ofEntries(
                Map.entry("simple.countdown(1)", 2),
                Map.entry("simple.size_of(1)", 4),
                Map.entry("simple.value_or_zero(1)", 2),
                Map.entry("simple.entries(1)", 1),
                Map.entry("simple.twice_a(1)", 1),
                Map.entry("simple.twice_b(1)", 1),
                Map.entry("simple.hello(0)", 1),
                Map.entry("simple.starts(0)", 1),
                Map.entry("simple.grade(1)", 3),
                Map.entry("simple.digits(1)", 2),
                Map.entry("simple.contains(2)", 4),
                Map.entry("simple.out_of_range(1)", 2),
                Map.entry("simple.digital_root(1)", 4),
                Map.entry("simple.twice_with_a_macro(1)", 1),
                Map.entry("simple.join(0)", 1),
                Map.entry("simple.double(0)", 1),
                Map.entry("simple.Point.new(2)", 1),
                Map.entry("simple.Point.norm(0)", 1),
                Map.entry("simple.Point.start(0)", 1),
                Map.entry("simple.Startable.start(0)", 1),
                Map.entry("simple.Startable.stop(0)", 1),
                Map.entry("simple.Stack.push(1)", 1),
                Map.entry("simple.Stack.len(0)", 1),
                Map.entry("simple.helpers.greeting(1)", 1)), complexity);
    }

    @Test
    void theNestingIsTheDepthOfTheControlStructures() {
        SystemModel model = model();
        // The loop holds the while and the if, which stand side by
        // side in it: the deepest one is two levels down.
        assertEquals(2, member(model, "simple.digital_root(1)").maxNestingDepth());
        // The for holds the if.
        assertEquals(2, member(model, "simple.contains(2)").maxNestingDepth());
        // The else if stands in the else of the if.
        assertEquals(2, member(model, "simple.grade(1)").maxNestingDepth());
        // A body without any control structure has a depth of zero.
        assertEquals(0, member(model, "simple.twice_a(1)").maxNestingDepth());
    }

    @Test
    void theModelHoldsNoGap() {
        SystemModel model = model();

        // The sample names three types of the project: the type the result
        // of new is written with, the type the structure of new builds, and
        // the type the parameter of size_of is written with. It names one
        // type of the standard library, the map of the entries function,
        // and the model does not miss it: a name that is written with a
        // module the project does not hold stands for a type of the
        // standard library, and its absence is not a gap of the model.
        assertEquals(3, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(3, model.referenceCounts(ReferenceKind.TYPE).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved());

        // No other kind of reference is a gap: the trait of the
        // implementation is one of the project, the six reads of a field
        // reach fields the project holds, and the static of the module is
        // read by one member.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).unresolved());

        // The model holds no gap at all.
        assertEquals(0, model.unresolvedReferences());
        assertTrue(model.unresolvedSamples().isEmpty());
    }

    @Test
    void theFieldsOfThePointAreRead() {
        SystemModel model = model();
        BehaviouralNode norm = member(model, "simple.Point.norm(0)");
        // The body of norm reads the two fields of its own type.
        assertEquals(Set.of("simple.Point#x", "simple.Point#y"), norm.accessesOwnData());
        assertTrue(norm.accessesForeignData().isEmpty());

        // The stack reads its own field too.
        BehaviouralNode push = member(model, "simple.Stack.push(1)");
        assertEquals(Set.of("simple.Stack#items"), push.accessesOwnData());
    }

    @Test
    void theGlobalOfTheModuleIsReadByOneMember() {
        SystemModel model = model();
        // The body of starts reads the static of the module, and no other
        // body does.
        assertEquals(1, model.referenceCounts(ReferenceKind.GLOBAL).total());
        assertEquals(1, model.referenceCounts(ReferenceKind.GLOBAL).resolved());
        List<Relation> edges = model.outgoingFrom(member(model, "simple.starts(0)"),
                RelationKind.GLOBAL_ACCESS);
        assertEquals(1, edges.size());
        assertEquals("simple.STARTS", edges.get(0).target().fqn());
    }

    @Test
    void theTwoFunctionsWithTheSameBodyShareTheirShape() {
        SystemModel model = model();
        BehaviouralNode first = member(model, "simple.twice_a(1)");
        BehaviouralNode second = member(model, "simple.twice_b(1)");
        // The two bodies are written the same way, so the lines of the two
        // bodies have the same signature.
        assertFalse(first.sourceLineHashes().isEmpty());
        assertEquals(first.sourceLineHashes(), second.sourceLineHashes());
    }

    @Test
    void theRulesOfTheFrontendAreTheOnesOfTheCore() {
        List<Rule> rules = new RustFrontend().defaultRules();
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules) {
            ids.add(rule.id());
        }
        // The language changes what a rule means and not what it is called:
        // the rule ids are the ones of the core.
        assertEquals(List.of(
                "GOD_CLASS", "GOD_CLASS_INFUSION", "BLOB_CLASS", "DATA_CLASS",
                "SCHIZOPHRENIC_CLASS", "DISTORTED_HIERARCHY", "UNDERUTILIZED_INTERFACE",
                "EXCESSIVE_COUPLING", "DATA_CLUMPS", "TRADITION_BREAKER", "MIDDLE_MAN",
                "UTILITY_CLASS", "DUPLICATED_CODE", "SIGNIFICANT_SIBLING_DUPLICATION",
                "SIGNIFICANT_INTERNAL_DUPLICATION",
                "FEATURE_ENVY", "INTENSIVE_COUPLING", "LONG_METHOD", "BLOB_OPERATION", "COMPLEX_METHOD",
                "LONG_PARAMETER_LIST", "MESSAGE_CHAINS", "DEEP_NESTING", "DIVERGENT_CHANGE",
                "SPECULATIVE_GENERALITY", "SHOTGUN_SURGERY", "SAP_BREAKER",
                "UNSTABLE_DEPENDENCIES", "SIGNIFICANT_EXTERNAL_DUPLICATION", "GOD_MODULE",
                "BLOB_MODULE", "DATA_MODULE", "SCHIZOPHRENIC_MODULE",
                "UNNECESSARY_COUPLING", "GLOBAL_DATA_ACCESS", "EXPOSED_STATE"), ids);
    }

    @Test
    void theFrontendIsRegistered() {
        boolean found = false;
        for (SourceFrontend frontend : ServiceLoader.load(SourceFrontend.class)) {
            if ("rust".equals(frontend.languageId())) {
                found = true;
                assertEquals("Rust", frontend.displayName());
            }
        }
        assertTrue(found, "the Rust frontend is not registered with the service loader");
    }

    /** The member of a qualified name, or a failure. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member named " + fqn);
    }

    /** The names of a list of attributes. */
    private static Set<String> namesOf(List<StructuralNode> fields) {
        Set<String> out = new LinkedHashSet<>();
        for (StructuralNode field : fields) {
            out.add(field.simpleName());
        }
        return out;
    }

    /** The qualified names of the members of a type. */
    private static Set<String> namesOfMembers(TypeNode type) {
        Set<String> out = new LinkedHashSet<>();
        for (BehaviouralNode member : type.members()) {
            out.add(member.fqn());
        }
        return out;
    }
}
