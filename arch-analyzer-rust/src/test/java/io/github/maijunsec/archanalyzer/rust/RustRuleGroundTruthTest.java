package io.github.maijunsec.archanalyzer.rust;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.InheritanceMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the findings: every rule, on a sample of its own.
 *
 * <p>The measures are checked against the truth elsewhere; this class asks
 * the question that comes after it: does a criterion of the rule set of Rust
 * fire when it should, and does it stay quiet when it should? A rule set
 * that is quietly wrong in one direction - a criterion that never fires,
 * or one that always fires - is the failure that a reader of a report cannot
 * see, because the report looks perfectly well formed either way.
 *
 * <p>Every sample under {@code rrules/} holds one kind of code, and the
 * comment of every file writes down the numbers the criterion of the rule is
 * read from. The test runs the command line over each of the seven groups
 * and compares the findings of the report with the ones that were counted
 * by hand: the rule, the entity, the level, the score and the evidence. The
 * set is compared and not only the list of the rules, so that a criterion
 * that starts firing where it should not shows up here as well.
 *
 * <p>The rule set of Rust holds thirty rules and the rule of the
 * architecture layer. The thresholds are the ones of the core and of the
 * other frontends; the language makes a difference in the criteria that
 * look at a hierarchy, and the rule set says where:
 *
 * <ul>
 *   <li>the criterion of the distorted hierarchy asks for a depth of more
 *       than two, and the tree of the classes of Rust is empty: the depth
 *       of a type is one, and only the tree of the promises has a depth;</li>
 *   <li>the criterion of the tradition breaker looks at the promises alone:
 *       a type that keeps a promise and has no member of its own is the most
 *       ordinary way of writing Rust, and a promise that extends a promise
 *       and writes nothing of its own is the Rust version of the rule;</li>
 *   <li>the criterion of the data class reads the members that carry
 *       real behaviour: a member that reads the data of its own type and
 *       does nothing else is an accessor, because Rust has no convention
 *       of accessors by name and the accessors are told apart by their
 *       body;</li>
 *   <li>the criterion of the siblings of the significant sibling duplication
 *       looks at the types that keep the same promise, for a trait
 *       implementation is the one relation the model keeps.</li>
 * </ul>
 *
 * <p>Every rule of the rule set of Rust fires on a sample of its own: none
 * of the thirty rules is out of reach of the language. Two of them
 * read the tree of the promises, and the sample of the hierarchies holds
 * the code that fires them:
 *
 * <ul>
 *   <li>the distorted hierarchy asks for a depth of more than two, and the
 *       tree of the promises is the tree of the traits: the chain of the
 *       sample is four deep, so the two deepest promises of it are reported;</li>
 *   <li>the tradition breaker asks for a promise that has a promised member
 *       and writes nothing of its own, and the child promise of the sample
 *       takes the promise of its parent over and writes nothing.</li>
 * </ul>
 *
 * <p>Writing this truth also pinned down the facts of the language that the
 * report rests on:
 *
 * <ul>
 *   <li>a module is a package of the model, and the packages nest the way
 *       the modules nest;</li>
 *   <li>a trait is a promise and not an ancestor: the edge of a trait
 *       implementation is recorded, but the core keeps the promises out of
 *       the tree of the classes, so the depth of a type that keeps a promise
 *       is one, the number of its ancestors is zero and the number of its
 *       direct descendants is zero; the promise that a promise extends is
 *       an edge of the tree of the promises, and that tree has a depth;</li>
 *   <li>the members of an implementation belong to the type it is of, and
 *       the members of a trait definition are the members of the trait;</li>
 *   <li>a type that holds another type holds it as a field: that is a
 *       composition and not an inheritance, and the model records it as an
 *       access to the data of the type that holds it;</li>
 *   <li>the receiver of a member is not a parameter, so {@code fn value(&self)}
 *       has no parameter at all;</li>
 *   <li>the name of a member is bound to a call by its name and its number
 *       of parameters, because Rust does not allow two members of the same
 *       name and the same number of parameters in one type;</li>
 *   <li>the generics are ordinary types: the name of a type parameter is a
 *       name the source declares, and it is never a type the model misses;
 *       a lifetime is not a type at all;</li>
 *   <li>the decision points are the branches: an if is one, an else if is
 *       one more, a match is the number of its arms, a loop is one, and the
 *       question mark of Rust propagates an error without branching;</li>
 *   <li>the visibility of a declaration is what it says: {@code pub} is
 *       public, {@code pub(crate)} is a package one, and a declaration that
 *       says nothing is private;</li>
 *   <li>the chain of calls is built of the calls alone: the reading of a
 *       field is not a link of the chain, so the chain of the sample of the
 *       chains holds six links;</li>
 *   <li>the macros are members of their module, and the body of a macro is
 *       blanked out before the parser sees it.</li>
 * </ul>
 */
class RustRuleGroundTruthTest {

    private static final Path RULES = Path.of("src", "test", "resources", "rrules");

    @Test
    @DisplayName("the rules of the simple kinds fire on their own samples")
    void theRulesOfTheSimpleKindsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("simple.json"), RULES.resolve("simple"), List.of(
                finding("DATA_MODULE", "simple.exposed", "MEDIUM", 1.6, "package_attributes", 12.0, "package_methods", 0.0),
                finding("EXPOSED_STATE", "simple.exposed.Exposed", "HIGH", 3.6,
                        "is_interface", 0.0, "noa", 12.0, "npa", 12.0, "is_enum", 0.0,
                        "nom", 0.0),
                finding("EXPOSED_STATE", "simple.data.Carrier", "MEDIUM", 2.0 * (1.0 + 0.0 / 3.0) * 0.6,
                        "is_interface", 0.0, "noa", 3.0, "npa", 3.0, "is_enum", 0.0,
                        "nom", 1.0),
                finding("EXPOSED_STATE", "simple.shotgun.Shared", "MEDIUM", 2.0 * (1.0 + 0.0 / 3.0) * 0.6,
                        "is_interface", 0.0, "noa", 3.0, "npa", 3.0, "is_enum", 0.0,
                        "nom", 0.0),
                // The two packages of the sample write the same block, so
                // the copy that crosses the packages is the external
                // duplication of the inFusion documentation.
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "simple.dup",
                        "HIGH", 4.8, "dup_lines_package", 24.0),
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "simple.sibling",
                        "MEDIUM", 2.56, "dup_lines_package", 16.0),
                // The two members of the copier write the same nine lines and
                // the member of the other type writes them as well, so nine
                // lines of each member of the copier are duplicated: the
                // type holds twenty-two lines, and the share is eighteen
                // divided by twenty-two.
                finding("DUPLICATED_CODE", "simple.dup.Copier", "MEDIUM", 3.24,
                        "dup_lines", 18.0, "dup_ratio", 18.0 / 22.0),
                // The two siblings write the same ten lines and their names
                // are of the same length, so the line of the declaration is
                // the same as well: eleven lines of each of them.
                finding("DUPLICATED_CODE", "simple.sibling.SiblingOne", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "simple.sibling.SiblingTwo", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                // The two attributes that the three readers read are read
                // by three other types, so they are the change hotspots of
                // the type: noa = 3 and shared_attributes = 2.
                finding("SHOTGUN_SURGERY", "simple.shotgun.Shared", "MEDIUM", 1.8,
                        "noa", 3.0, "shared_attributes", 2.0),
                finding("DATA_CLUMPS", "simple.clump.Carrier", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "simple.clump.SourceOne", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "simple.clump.SourceThree", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "simple.clump.SourceTwo", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DIVERGENT_CHANGE", "simple.diverge.Target", "MEDIUM", 1.6,
                        "client_classes", 5.0, "nom", 8.0),
                // The two siblings keep the same promise, so they are the
                // children of it and their siblings: the duplication between
                // them is the one of the siblings.
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "simple.sibling.SiblingOne",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "simple.sibling.SiblingTwo",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                finding("DATA_CLASS", "simple.exposed.Exposed", "LOW", 0.8, "nom_nonacc", 0.0, "wmc_sub", 0.0, "noa", 12.0),
                finding("DATA_CLASS", "simple.data.Carrier", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("DATA_CLASS", "simple.shotgun.Shared", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("MIDDLE_MAN", "simple.middleman.Forwarder", "LOW", 0.8,
                        "delegations", 2.0, "nom", 2.0),
                finding("SPECULATIVE_GENERALITY", "simple.speculative.Speculative",
                        "LOW", 0.64, "nom", 8.0, "unused_members", 8.0),
                // A promise that nobody keeps is an underutilized abstraction
                // in Rust as well: the trait is a type of the model with the
                // kind of an interface, and no type keeps it.
                finding("UNDERUTILIZED_INTERFACE", "simple.iface.Lonely", "LOW", 0.3,
                        "fanin", 0.0, "is_interface", 1.0, "nom", 1.0),
                finding("UTILITY_CLASS", "simple.diverge.Target", "LOW", 0.6,
                        "noa", 0.0, "nom", 8.0),
                finding("UTILITY_CLASS", "simple.speculative.Speculative", "LOW", 0.6,
                        "noa", 0.0, "nom", 8.0),
                finding("UTILITY_CLASS", "simple.utility.Helpers", "LOW", 0.3,
                        "noa", 0.0, "nom", 3.0),
                // The file imports a type that it never uses: the use
                // declaration binds the name, and nothing of the file mentions
                // it, so the frontend marks it as an import that nothing uses.
                finding("UNNECESSARY_COUPLING", "simple.unused.Holder", "LOW", 0.3,
                        "unused_imports", 1.0)));
    }

    @Test
    @DisplayName("the rules of the hierarchies fire on the tree of the promises")
    void theRulesOfTheHierarchiesFireOnTheTreeOfThePromises(@TempDir Path dir) throws Exception {
        // The hierarchy of Rust is the promise a type keeps, and a promise
        // is not an ancestor: the tree of the classes of Rust is empty, so
        // the depth of a type that keeps a promise is one. The tree of the
        // promises is the tree of the traits, and the two rules of the
        // family read it:
        //
        //   * the distorted hierarchy asks for a depth of more than two,
        //     and the chain of the promises of the sample is four deep: the
        //     third promise is three deep and the fourth one is four deep,
        //     so the rule fires on the two of them;
        //   * the tradition breaker asks for a promise that has a promised
        //     member and writes nothing of its own: the child promise
        //     takes the promise of its parent over and writes nothing, so
        //     it inherits one promised member and writes none;
        //   * the sample of the composition shows that a type that holds
        //     another type holds it as a field: the model records it as an
        //     access to the data of the type that holds it, and the depth
        //     of the holder stays one.
        assertFindings(dir.resolve("hierarchy.json"), RULES.resolve("hierarchy"), List.of(
                // The third promise of the chain is three deep: dit = 3 and
                // the criterion asks for more than two.
                finding("DISTORTED_HIERARCHY", "hierarchy.deep.Level2", "MEDIUM", 1.8,
                        "dit", 3.0, "ndd", 1.0),
                // The fourth promise of the chain is four deep: dit = 4.
                finding("DISTORTED_HIERARCHY", "hierarchy.deep.Level3", "MEDIUM", 2.4,
                        "dit", 4.0, "ndd", 0.0),
                // The child promise takes the promise of its parent over and
                // writes nothing of its own: it is a promise, it inherits
                // one promised member and it writes none, so the criterion
                // holds.
                finding("TRADITION_BREAKER", "hierarchy.tradition.Child", "LOW", 0.4,
                        "is_interface", 1.0, "noi", 1.0, "nnew", 0.0)));

        // The measures the two rules are written over, counted by hand on
        // the model of the sample.
        SystemModel model = new RustFrontend().parse(
                ParseRequest.ofSources(List.of(RULES.resolve("hierarchy"))));
        MetricContext context = new MetricContext(model);
        for (TypeNode type : model.types()) {
            // Rust has no superclass at all.
            assertEquals(0, context.value(new RelationShapeMetrics.NooSuperclass(), type).intValue(),
                    "the members overridden from a superclass of " + type.fqn());
            if (type.kind() != TypeKind.INTERFACE) {
                // A promise is not an ancestor, so the tree of the classes
                // of Rust is empty: the depth of a type that is not a
                // promise is one, the number of its ancestors is zero and
                // the number of its direct descendants is zero.
                assertEquals(1, context.value(new InheritanceMetrics.Dit(), type).intValue(),
                        "the depth of " + type.fqn());
                assertEquals(0, context.value(new InheritanceMetrics.Ancestors(), type).intValue(),
                        "the ancestors of " + type.fqn());
                assertEquals(0, context.value(new InheritanceMetrics.Ndd(), type).intValue(),
                        "the direct descendants of " + type.fqn());
                assertEquals(0, context.value(new InheritanceMetrics.Hit(), type).intValue(),
                        "the height of the tree of " + type.fqn());
            }
        }

        // The tree of the promises, counted by hand on the sample: the
        // chain of the promises of the file of the deep sample is four
        // deep - the depth of a promise is the number of the promises above
        // it plus one, the number of its ancestors is that number without
        // the one, the number of its direct descendants is one for every
        // promise that extends it, and the height of its subtree is the
        // depth of the deepest promise below it.
        Map<String, int[]> tree = Map.of(
                "hierarchy.deep.Level0", new int[] {1, 0, 1, 3},
                "hierarchy.deep.Level1", new int[] {2, 1, 1, 2},
                "hierarchy.deep.Level2", new int[] {3, 2, 1, 1},
                "hierarchy.deep.Level3", new int[] {4, 3, 0, 0},
                "hierarchy.tradition.Parent", new int[] {1, 0, 1, 1},
                "hierarchy.tradition.Child", new int[] {2, 1, 0, 0});
        for (Map.Entry<String, int[]> entry : tree.entrySet()) {
            TypeNode type = model.typeByFqn(entry.getKey()).orElseThrow();
            int[] expected = entry.getValue();
            assertEquals(expected[0], context.value(new InheritanceMetrics.Dit(), type).intValue(),
                    "the depth of " + type.fqn());
            assertEquals(expected[1], context.value(new InheritanceMetrics.Ancestors(), type).intValue(),
                    "the ancestors of " + type.fqn());
            assertEquals(expected[2], context.value(new InheritanceMetrics.Ndd(), type).intValue(),
                    "the direct descendants of " + type.fqn());
            assertEquals(expected[3], context.value(new InheritanceMetrics.Hit(), type).intValue(),
                    "the height of the tree of " + type.fqn());
        }

        // The promised members of every promise and the members it writes
        // of its own, counted by hand: the chain of the promises is four
        // deep, so the fourth promise inherits the three of the promises
        // above it and writes one of its own, and the child promise
        // inherits the one of its parent and writes none.
        Map<String, int[]> promised = Map.of(
                "hierarchy.deep.Level0", new int[] {0, 1},
                "hierarchy.deep.Level1", new int[] {1, 1},
                "hierarchy.deep.Level2", new int[] {2, 1},
                "hierarchy.deep.Level3", new int[] {3, 1},
                "hierarchy.tradition.Parent", new int[] {0, 1},
                "hierarchy.tradition.Child", new int[] {1, 0});
        for (Map.Entry<String, int[]> entry : promised.entrySet()) {
            TypeNode type = model.typeByFqn(entry.getKey()).orElseThrow();
            int[] expected = entry.getValue();
            assertEquals(expected[0], context.value(new RelationShapeMetrics.Noi(), type).intValue(),
                    "the promised members of " + type.fqn());
            assertEquals(expected[1], context.value(new RelationShapeMetrics.Nnew(), type).intValue(),
                    "the own members of " + type.fqn());
        }

        // The type that keeps the deepest promise holds the four members the
        // traits promise and adds none of its own: noi = 4, noo = 4 and
        // nnew = 0. It is not a tradition breaker, because it is not a
        // trait: a type that keeps a promise and has no member of its own is
        // the most ordinary way of writing Rust.
        TypeNode holder = model.typeByFqn("hierarchy.deep.Holder").orElseThrow();
        assertEquals(4, context.value(new RelationShapeMetrics.Noi(), holder).intValue(),
                "the promised members of the holder");
        assertEquals(4, context.value(new RelationShapeMetrics.Noo(), holder).intValue(),
                "the members the holder keeps");
        assertEquals(0, context.value(new RelationShapeMetrics.Nnew(), holder).intValue(),
                "the members the holder adds");

        // The composition: the holder reads the field of its own type and
        // the field of the type it holds, and the type it holds is no
        // ancestor of the holder.
        TypeNode composed = model.typeByFqn("hierarchy.composition.Holder").orElseThrow();
        BehaviouralNode reader = composed.members().stream()
                .filter(member -> member.simpleName().equals("value"))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of("hierarchy.composition.Holder#inner"), reader.accessesOwnData());
        assertEquals(Set.of("hierarchy.composition.Inner#value"), reader.accessesForeignData());
    }

    @Test
    @DisplayName("the rules of the methods fire on their own samples")
    void theRulesOfTheMethodsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("method.json"), RULES.resolve("method"), List.of(
                finding("EXPOSED_STATE", "method.envy.Bag", "HIGH", 3.6, "is_interface", 0.0, "is_enum", 0.0, "nom", 0.0, "npa", 6.0, "noa", 6.0),
                finding("BLOB_OPERATION", "method.complex.ComplexOne.complex(1)",
                        "MEDIUM", 3.2, "cyclo", 22.0, "loc", 67.0),
                finding("FEATURE_ENVY", "method.envy.Envious.total(1)", "MEDIUM", 2.4,
                        "atfd", 6.0, "fdp", 1.0, "laa", 0.0),
                finding("INTENSIVE_COUPLING", "method.intensive.Intensive.total(3)",
                        "MEDIUM", 1.92, "external_calls", 12.0, "external_types", 3.0),
                // The chain of the calls is written in the source and the
                // frontend of Rust keeps the chains of the calls: the
                // reading of the attribute is not a link of the chain, for
                // it is not a call, so the five calls of `next` and the one
                // of `value` are the six links of it and the length of the
                // chain is six. The criterion of the rule asks for five, so
                // the rule fires at the level of the rule, which is MEDIUM,
                // and its score is the rank of the level times the weight
                // of the rule: two times 0.8 = 1.6.
                finding("MESSAGE_CHAINS", "method.chains.Chained.length(0)", "MEDIUM", 1.92,
                        "chain_length", 6.0),
                finding("DEEP_NESTING", "method.nesting.DeeplyNested.nested(1)", "MEDIUM", 1.87,
                        "max_nesting", 4.0),
                finding("COMPLEX_METHOD", "method.complex.ComplexOne.complex(1)", "LOW", 0.44,
                        "cyclo", 22.0),
                // The bags hold nothing but attributes, so they are data
                // classes: Rust has no convention of accessors, so a type
                // that holds no member at all is a data class as well.
                finding("DATA_CLASS", "method.envy.Bag", "LOW", 0.8,
                        "noa", 6.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("LONG_METHOD", "method.lengthy.LongOne.long(1)", "LOW", 0.48,
                        "loc", 84.0),
                // The receiver of a member is not a parameter, so the six
                // parameters are the six the signature writes.
                finding("LONG_PARAMETER_LIST", "method.params.ManyParameters.combine(6)",
                        "LOW", 0.6, "nparam", 6.0),
                // The operations of Rust are static functions, so a
                // type that holds nothing but them is a utility class.
                finding("UTILITY_CLASS", "method.intensive.First", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "method.intensive.Second", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "method.intensive.Third", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "method.intensive.Sparse", "LOW", 0.3,
                        "nom", 3.0, "noa", 0.0)));
    }

    @Test
    @DisplayName("the rules of the coupling fire on their own samples")
    void theRulesOfTheCouplingFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        List<Map<String, Object>> expected = new ArrayList<>();
        expected.add(finding("SIGNIFICANT_INTERNAL_DUPLICATION", "coupling.god.GodClass",
                "HIGH", 4.8, "dup_lines_local", 272.0));
        // The package of the capsules is not abstract, it depends on nobody
        // and one package depends on it, so it breaks the stable abstraction.
        expected.add(finding("SAP_BREAKER", "coupling.capsules", "HIGH", 6.0,
                "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0));
        // The seventeen members of the god class read ten attributes of five
        // capsules and nothing of their own type, so every one of them is a
        // feature envy as well.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("FEATURE_ENVY",
                    "coupling.god.GodClass.member" + index + "(5)", "MEDIUM", 4.0,
                    "atfd", 10.0, "fdp", 5.0, "laa", 0.0));
        }
        expected.add(finding("GOD_CLASS", "coupling.god.GodClass", "MEDIUM", 4.0,
                "afd", 10.0, "atfd_max", 10.0, "tcc", 0.0, "wmc", 68.0));
        expected.add(finding("GOD_CLASS_INFUSION", "coupling.god.GodClass", "MEDIUM", 3.33,
                "cpfd", 5.0, "tcc", 0.0, "woc", 68.0));
        expected.add(finding("SCHIZOPHRENIC_CLASS", "coupling.schizo.Schizophrenic",
                "MEDIUM", 3.2, "tcc", 0.0, "nif", 2.0, "client_classes", 3.0));

        expected.add(finding("EXCESSIVE_COUPLING", "coupling.excessive.Excessive", "MEDIUM", 1.54,
                "cbo", 22.0));
        // Five parameters are a long list, so the seventeen members of the
        // god class are reported.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("LONG_PARAMETER_LIST",
                    "coupling.god.GodClass.member" + index + "(5)", "LOW", 0.5, "nparam", 5.0));
        }
        expected.add(finding("MIDDLE_MAN", "coupling.excessive.Excessive", "LOW", 0.8,
                "delegations", 21.0, "nom", 21.0));
        expected.add(finding("MIDDLE_MAN", "coupling.schizo.Schizophrenic", "LOW", 0.8,
                "delegations", 13.0, "nom", 13.0));
        expected.add(finding("SPECULATIVE_GENERALITY", "coupling.god.GodClass", "LOW", 0.8,
                "nom", 17.0, "unused_members", 17.0));
        expected.add(finding("UTILITY_CLASS", "coupling.excessive.Excessive", "LOW", 0.6,
                "noa", 0.0, "nom", 21.0));

        expected.add(finding("UTILITY_CLASS", "coupling.god.GodClass", "LOW", 0.6,
                "noa", 0.0, "nom", 17.0));
        expected.add(finding("UTILITY_CLASS", "coupling.schizo.Schizophrenic", "LOW", 0.6,
                "noa", 0.0, "nom", 13.0));
        // The client of the excessive class calls seventeen of its members:
        // the calls are many and they concentrate in one type, so it is an
        // intensive coupling. The god class of Rust has no client.
        expected.add(finding("INTENSIVE_COUPLING", "coupling.excessive.ExcessiveClient.call(1)",
                "MEDIUM", 2.72, "external_calls", 17.0, "external_types", 1.0));
        expected.add(finding("DATA_MODULE", "coupling.capsules", "MEDIUM", 1.6, "package_attributes", 10.0, "package_methods", 0.0));
        assertFindings(dir.resolve("coupling.json"), RULES.resolve("coupling"), expected);
    }

    @Test
    @DisplayName("the rules of the packages fire on their own samples")
    void theRulesOfThePackagesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("packages.json"), RULES.resolve("packages"), List.of(
                finding("SAP_BREAKER", "packages.p1", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("SAP_BREAKER", "packages.p2", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("SAP_BREAKER", "packages.stable", "HIGH", 6.0,
                        "a", 0.0, "ca", 3.0, "ce", 1.0, "if", 0.25),
                finding("SAP_BREAKER", "packages.unstable", "MEDIUM", 2.22,
                        "a", 0.0, "ca", 1.0, "ce", 2.0, "if", 2.0 / 3.0),
                finding("UNSTABLE_DEPENDENCIES", "packages.stable", "HIGH", 2.44,
                        "ca", 3.0, "ce", 1.0, "if", 0.25, "max_dep_if", 2.0 / 3.0)));
    }

    @Test
    @DisplayName("the schizophrenic module fires on its own sample")
    void theSchizophrenicModuleFiresOnItsOwnSample(@TempDir Path dir) throws Exception {
        // The sample holds eleven packages: five of them use the module and
        // the module uses five of them, so ca = 5 and ce = 5 and the
        // criterion of the schizophrenic module holds. The value is exactly
        // the threshold, so the degree of the finding is zero and the score is
        // the score of the band (2.0) times the weight of the rule (0.8).
        assertFindings(dir.resolve("split.json"), RULES.resolve("split"), List.of(
                finding("SCHIZOPHRENIC_MODULE", "split.center", "MEDIUM", 1.6,
                        "ca", 5.0, "ce", 5.0)));
    }

    @Test
    @DisplayName("the rule of the global data fires on its own sample")
    void theRuleOfTheGlobalDataFiresOnItsOwnSample(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("globals.json"), RULES.resolve("globals"), List.of(
                finding("SAP_BREAKER", "globals.source", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("GLOBAL_DATA_ACCESS", "globals.reader.Reader", "MEDIUM", 0.8,
                        "cross_package_global_accesses", 1.0)));
    }

    @Test
    @DisplayName("the rule of the architecture fires on a cycle of two packages")
    void theRuleOfTheArchitectureFiresOnACycleOfTwoPackages(@TempDir Path dir) throws Exception {
        JsonNode root = report(dir.resolve("architecture.json"),
                RULES.resolve("architecture"));
        JsonNode flaws = root.get("flaws");

        TreeSet<String> wanted = new TreeSet<>(List.of(
                "CYCLIC_DEPENDENCIES ",
                "SAP_BREAKER architecture.left",
                "SAP_BREAKER architecture.right",
                "UNSTABLE_DEPENDENCIES architecture.left",
                "UNSTABLE_DEPENDENCIES architecture.right"));
        TreeSet<String> actual = new TreeSet<>();
        for (JsonNode flaw : flaws) {
            actual.add(flaw.get("flawId").asText() + " " + entity(flaw));
        }
        assertEquals(wanted, actual, "the findings of the report");

        // The cycle: two modules, and the break point is one of them.
        JsonNode cycle = flaw(flaws, "CYCLIC_DEPENDENCIES");
        assertEquals("HIGH", cycle.get("severity").asText());
        assertEquals(3.2, cycle.get("score").asDouble(), 1e-9);
        assertEquals(2.0, cycle.get("evidence").get("cycleSize").asDouble(), 1e-9);
        TreeSet<String> members = new TreeSet<>();
        cycle.get("evidence").get("cycleMembers")
                .forEach(node -> members.add(node.asText()));
        assertEquals(new TreeSet<>(List.of("architecture.left", "architecture.right")), members);
        String breakPoint = cycle.get("evidence").get("suggestedBreakPoint").asText();
        assertTrue(members.contains(breakPoint),
                "the break point is one of the modules of the cycle");

        // The edge that closes the cycle is named, and the origin of the edge
        // as well: that is the drill-down to the cause that inFusion asks for.
        String closingEdge = cycle.get("evidence").get("closingEdge").asText();
        String[] ends = closingEdge.split(" -> ");
        assertEquals(2, ends.length, "the edge that closes the cycle has two ends");
        assertTrue(members.contains(ends[0]) && members.contains(ends[1]),
                "the two ends of the edge that closes the cycle are the modules of the cycle");
        JsonNode origins = cycle.get("evidence").get("closingEdgeOrigins");
        assertTrue(origins.isArray() && origins.size() > 0,
                "the edge that closes the cycle has an origin");
        boolean originInPackage = false;
        for (JsonNode origin : origins) {
            if (holdsEntity(root, ends[0], origin.asText())) {
                originInPackage = true;
            }
        }
        assertTrue(originInPackage,
                "the origin of the edge is an entity of the package the edge starts at");

        // The module that breaks the stable abstraction: it is not abstract,
        // it depends on one module and one module depends on it, so its
        // instability is one divided by two.
        JsonNode sap = flaw(flaws, "SAP_BREAKER", "architecture.left");
        assertEquals("MEDIUM", sap.get("severity").asText());
        assertEquals(3.33, sap.get("score").asDouble(), 1e-9);
        assertEquals(0.0, sap.get("evidence").get("a").asDouble(), 1e-9);
        assertEquals(1.0, sap.get("evidence").get("ca").asDouble(), 1e-9);
        assertEquals(1.0, sap.get("evidence").get("ce").asDouble(), 1e-9);
        assertEquals(0.5, sap.get("evidence").get("if").asDouble(), 1e-9);

        // The module that breaks the stable dependency: it depends on a
        // module that is just as unstable as it is.
        JsonNode unstable = flaw(flaws, "UNSTABLE_DEPENDENCIES", "architecture.left");
        assertEquals("MEDIUM", unstable.get("severity").asText());
        assertEquals(1.0, unstable.get("score").asDouble(), 1e-9);
        assertEquals(0.5, unstable.get("evidence").get("max_dep_if").asDouble(), 1e-9);
    }

    @Test
    @DisplayName("the blob class rule fires on a type of more than a thousand lines")
    void theBlobClassRuleFiresOnABigType(@TempDir Path dir) throws Exception {
        Path source = dir.resolve("blob");
        Files.createDirectories(source);
        // A hundred members of fifteen lines each: the type holds a
        // thousand and a half lines. Every member decides four times, so
        // the complexity of the type is five hundred.
        StringBuilder text = new StringBuilder();
        text.append("/// A type that holds more than a thousand lines.\n");
        text.append("pub struct Blob;\n");
        text.append("\n");
        text.append("impl Blob {\n");
        for (int index = 0; index < 100; index++) {
            text.append("    /// Member").append(index).append(" decides three times.\n");
            text.append("    pub fn member").append(index).append("(&self, value: i32) -> i32 {\n");
            text.append("        let mut result = value;\n");
            text.append("        for step in 0..3 {\n");
            for (int step = 0; step < 3; step++) {
                text.append("            if result > ").append(step).append(" {\n");
                text.append("                result = result + 1;\n");
                text.append("            }\n");
            }
            text.append("        }\n");
            text.append("        result\n");
            text.append("    }\n");
            text.append("\n");
        }
        text.append("}\n");
        Files.writeString(source.resolve("lib.rs"), text.toString());

        assertFindings(dir.resolve("blob.json"), source, List.of(
                finding("BLOB_MODULE", "blob", "MEDIUM", 2.8, "package_loc", 1500.0, "package_cyclo", 500.0),
                finding("GOD_MODULE", "blob", "MEDIUM", 2.13, "package_cyclo", 500.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "blob.Blob",
                        "HIGH", 4.8, "dup_lines_local", 1400.0),
                finding("BLOB_CLASS", "blob.Blob", "MEDIUM", 2.8,
                        "cyclo", 500.0, "loc", 1500.0),
                finding("SPECULATIVE_GENERALITY", "blob.Blob", "LOW", 0.8,
                        "nom", 100.0, "unused_members", 100.0),
                finding("UTILITY_CLASS", "blob.Blob", "LOW", 0.6,
                        "noa", 0.0, "nom", 100.0)));
    }

    /**
     * Runs the command line over the sample and compares the findings of the
     * report with the ones that were counted by hand.
     */
    private static void assertFindings(Path report, Path source,
                                       List<Map<String, Object>> expected)
            throws IOException, InterruptedException {
        JsonNode root = report(report, source);
        JsonNode flaws = root.get("flaws");

        TreeSet<String> wanted = new TreeSet<>();
        for (Map<String, Object> finding : expected) {
            wanted.add(finding.get("id") + " " + finding.get("entity"));
        }
        TreeSet<String> actual = new TreeSet<>();
        for (JsonNode flaw : flaws) {
            actual.add(flaw.get("flawId").asText() + " " + entity(flaw));
        }
        assertEquals(wanted, actual, "the findings of the report");

        for (JsonNode flaw : flaws) {
            String key = flaw.get("flawId").asText() + " " + entity(flaw);
            Map<String, Object> finding = expected.stream()
                    .filter(candidate -> key.equals(candidate.get("id") + " "
                            + candidate.get("entity")))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no truth for " + key));
            assertEquals(finding.get("severity"), flaw.get("severity").asText(),
                    "the level of " + key);
            assertEquals((Double) finding.get("score"), flaw.get("score").asDouble(), 1e-9,
                    "the score of " + key);
            Map<String, Double> evidence = new LinkedHashMap<>();
            flaw.get("evidence").fields().forEachRemaining(entry ->
                    evidence.put(entry.getKey(), entry.getValue().asDouble()));
            assertEquals(finding.get("evidence"), evidence, "the evidence of " + key);
        }
    }

    /** Runs the command line over the sample and returns the report. */
    private static JsonNode report(Path report, Path source)
            throws IOException, InterruptedException {
        run(source, report);
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        assertTrue(root.get("flaws") != null, "the report holds no findings");
        return root;
    }

    /**
     * Whether the package of the report holds the entity.
     *
     * <p>The entity is the type itself or one of its members: the name of a
     * member begins with the name of its type. The name of a type does not
     * begin with the name of its package in every language - in C/C++ the
     * package is the directory of the file that names the type - so the
     * report is asked, and not the naming convention.
     */
    private static boolean holdsEntity(JsonNode root, String packageFqn, String entityFqn) {
        for (JsonNode pkg : root.get("packages").get("items")) {
            if (!packageFqn.equals(pkg.get("fqn").asText())) {
                continue;
            }
            for (JsonNode type : pkg.get("types")) {
                String typeFqn = type.asText();
                if (entityFqn.equals(typeFqn)) {
                    return true;
                }
                if (entityFqn.length() > typeFqn.length() && entityFqn.startsWith(typeFqn)) {
                    char next = entityFqn.charAt(typeFqn.length());
                    if (!Character.isLetterOrDigit(next) && next != '_') {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The entity of a finding; a finding of the architecture layer has none. */
    private static String entity(JsonNode flaw) {
        JsonNode value = flaw.get("entity");
        return value == null || value.isNull() ? "" : value.asText();
    }

    /** The finding of the report with the given rule and entity. */
    private static JsonNode flaw(JsonNode flaws, String id, String entity) {
        for (JsonNode flaw : flaws) {
            if (flaw.get("flawId").asText().equals(id) && entity(flaw).equals(entity)) {
                return flaw;
            }
        }
        throw new AssertionError("the report holds no finding " + id + " " + entity);
    }

    /** The finding of the report with the given rule; it has no entity. */
    private static JsonNode flaw(JsonNode flaws, String id) {
        return flaw(flaws, id, "");
    }

    /** The truth of one finding: the rule, the entity, the level, the score and the evidence. */
    private static Map<String, Object> finding(String id, String entity, String severity,
                                                double score, Object... evidence) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("id", id);
        finding.put("entity", entity);
        finding.put("severity", severity);
        finding.put("score", score);
        Map<String, Double> values = new LinkedHashMap<>();
        for (int index = 0; index < evidence.length; index += 2) {
            values.put((String) evidence[index], (Double) evidence[index + 1]);
        }
        finding.put("evidence", values);
        return finding;
    }

    /**
     * Runs the command line over the sample and writes the report.
     *
     * <p>The command line is run in a process of its own, because it is the
     * way a user runs it and because it is the only way to reach the entry
     * point from outside of the package of the command line.
     */
    private static void run(Path source, Path report) throws IOException, InterruptedException {
        String runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder builder = new ProcessBuilder(runtime, "-cp", classpath,
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", source.toAbsolutePath().toString(),
                "--lang", "rust",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
    }
}
