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

package io.archanalyzer.audit;

import io.archanalyzer.core.analysis.Analyzer;
import io.archanalyzer.core.frontend.FrontendRegistry;
import io.archanalyzer.core.frontend.ParseRequest;
import io.archanalyzer.core.frontend.SourceFrontend;
import io.archanalyzer.core.metrics.MetricCalculator;
import io.archanalyzer.core.metrics.MetricContext;
import io.archanalyzer.core.metrics.MetricRegistry;
import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.ModelEntity;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.SystemEntity;
import io.archanalyzer.core.model.SystemModel;
import io.archanalyzer.core.model.TypeKind;
import io.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * The audit of the capability: what every measure of the registry can mean in every language.
 *
 * <p>The other two audits of this module ask whether a measure <em>computes</em> and whether
 * it computes the <em>same number</em> in every language. This one asks the third question:
 * whether the measure can mean the same thing at all. A measure that computes is not
 * necessarily a measure that says something.
 *
 * <p>Every one of the 105 ids is given a verdict in each of the nine languages, and the
 * verdict is one of three:
 *
 * <ul>
 *   <li><strong>full</strong> - the language has the thing the measure counts, and the
 *       frontend reads it the way the measure is written;</li>
 *   <li><strong>degraded</strong> - the language has the thing, but the tool cannot see all
 *       of it: the measure computes and it is too small, or it never leaves zero;</li>
 *   <li><strong>not applicable</strong> - the language has no such thing, so the measure
 *       has no meaning there and no rule of that language may use it;</li>
 *   <li><strong>unreliable</strong> - the measure computes, but the number is not the
 *       number the measure describes: the frontend resolves a fact wrongly.</li>
 * </ul>
 *
 * <p>The difference between the last two is the important one. A measure that does not
 * apply is a fact of the language and nothing is wrong. A measure that is degraded is a
 * gap of the tool: the language has the thing and the tool does not see it.
 *
 * <p>The verdicts are not opinions. Each one rests on a fact of the model that the
 * frontend of the language produces, and the facts are measured here:
 *
 * <ul>
 *   <li>the language that has no global variable holds no package level variable, and the
 *       three measures of the global data are therefore without an object to count;</li>
 *   <li>the language that has no class inheritance holds no class hierarchy edge, and the
 *       seven measures of the depth of the hierarchy read one and zero;</li>
 *   <li>the language that cannot resolve the type of a receiver resolves fewer calls than
 *       the others do on the same program, and the thirty-four measures of the coupling
 *       read zero;</li>
 *   <li>the language whose types are not marked as exported holds no exported type, and
 *       the measure of the export is zero on every type;</li>
 *   <li>the language whose structs are registered as classes holds no structure, and the
 *       measure of the structure is zero on every type;</li>
 *   <li>the language whose imports are not recorded holds no unused import, and the
 *       measure of the unused import is zero on every type.</li>
 * </ul>
 *
 * <p>The test reads the matrix of the documentation of the audit and compares it with the
 * matrix of this class, so that the two cannot drift apart, and it counts the measures
 * that the two programs of the audit never exercise - the blind spots of the audit itself.
 */
class MetricCapabilityAuditTest {

    /** The languages of the audit, in the order of the columns of the matrix. */
    private static final List<String> LANGUAGES = List.of(
            "java", "python", "cxx", "typescript", "javascript", "arkts", "kotlin", "go", "rust");

    /** The verdict of a measure that the language has and the tool reads. */
    private static final String FULL = "full";

    /** The verdict of a measure that the language has and the tool cannot read all of. */
    private static final String DEGRADED = "degraded";

    /** The verdict of a measure that the language has no use for. */
    private static final String NOT_APPLICABLE = "not applicable";

    /** The verdict of a measure whose number the frontend gets wrong. */
    private static final String UNRELIABLE = "unreliable";

    /** The measures of the registry. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();
    /**
     * The measures that a language has no use for, because the language has no such thing.
     *
     * <p>Each entry is a measure of the registry and the languages it does not apply to.
     */
    private static Map<String, List<String>> notApplicable() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        // A language without an interface has no contract: the predicate is without an
        // object. Python, C/C++ and JavaScript have no interface syntax.
        map.put("IS_INTERFACE", List.of("python", "cxx", "javascript"));
        // A language without an enumeration: Python has a class that derives from the
        // enumeration of the standard library, Go has a type of an integer and JavaScript
        // has an object of constants.
        map.put("IS_ENUM", List.of("python", "javascript", "go"));
        // A language without a structure: Java, Python, JavaScript and Kotlin have no
        // keyword that declares one.
        map.put("IS_STRUCT", List.of("java", "python", "javascript", "kotlin"));
        // A language without an abstract class: JavaScript has none.
        map.put("IS_ABSTRACT", List.of("javascript"));
        // The export mark is a thing of the TypeScript family: Java, Python, C/C++ and
        // Kotlin have no keyword that declares a type exported to the other modules.
        map.put("IS_EXPORTED", List.of("java", "python", "cxx", "kotlin"));
        // A language without a static member: Go and Rust have none. The static of the
        // module of Rust is a global variable and is counted as one.
        map.put("NSTATIC", List.of("go", "rust"));
        map.put("NSTATIC_FIELDS", List.of("go", "rust"));
        // A language without an import: C/C++ has an include and Go refuses an unused
        // import at compile time.
        map.put("UNUSED_IMPORTS", List.of("cxx", "go"));
        // A language without a global variable: a field at file scope is not legal Java.
        map.put("GAGD", List.of("java"));
        map.put("GLOBAL_ACCESSES", List.of("java"));
        map.put("CROSS_PACKAGE_GLOBAL_ACCESSES", List.of("java"));
        // A language without a class inheritance: Go embeds and Rust holds. What Go and
        // Rust have is a contract, and the contract family is measured - the family of
        // the class hierarchy is not.
        map.put("DIT", List.of("go", "rust"));
        map.put("ANCESTORS", List.of("go", "rust"));
        map.put("NDD", List.of("go", "rust"));
        map.put("HIT", List.of("go", "rust"));
        map.put("AVG_NDD", List.of("go", "rust"));
        map.put("AVG_HIT", List.of("go", "rust"));
        map.put("DESCENDANT_RATIO", List.of("go", "rust"));
        // The override of a superclass: Go and Rust have no superclass at all.
        map.put("NOO_SUPERCLASS", List.of("go", "rust"));
        // The field of an ancestor: the ancestor of Go and of Rust is a contract, and a
        // contract holds no field.
        map.put("INHERITED_USED", List.of("go", "rust"));
        map.put("INHERITED_FIELDS", List.of("go", "rust"));
        // A language without an abstract class has no abstractness.
        map.put("A", List.of("javascript"));
        map.put("SYS_ABSTRACTNESS", List.of("javascript"));
        // A language without a function at the scope of the module: Java has none.
        map.put("SYS_FREE_FUNCTIONS", List.of("java"));
        return map;
    }

    /**
     * The measures that the tool cannot read all of in a language, although the language
     * has the thing they count.
     *
     * <p>Each entry is a measure of the registry and the languages it is degraded in.
     */
    private static Map<String, List<String>> degraded() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        List<String> javascript = List.of("javascript");
        // JavaScript without a type: the receiver of a call and of a field is not known, so
        // the call is not resolved and the data is not attributed to a type. The whole
        // family of the coupling reads zero.
        for (String id : List.of("CBO", "FANOUT", "FANIN", "RFC", "CALLERS", "CLIENT_CLASSES",
                "INDIRECT_DEPS", "AFFECTED_CALLERS", "UNUSED_MEMBERS", "RECURSIVE", "DELEGATIONS",
                "SYS_CALLS", "SYS_AVG_FANOUT")) {
            map.put(id, javascript);
        }
        // The foreign data of the same reason: the provider of the data is not known.
        for (String id : List.of("ATFD", "FDP", "LAA", "AFD", "ATFD_MAX", "FDP_MAX", "LAA_MIN",
                "ATFD_W", "ATTR", "ACCESSED_TYPES", "CPFD", "SHARED_ATTRIBUTES")) {
            map.put(id, javascript);
        }
        // The edges of the packages and of the types are drawn from the calls and from the
        // references, so the coupling of the packages is blind as well.
        for (String id : List.of("IF", "CE", "CA", "MAX_DEP_IF", "MIF", "D",
                "SYS_TYPE_DEPS", "SYS_PACKAGE_DEPS")) {
            map.put(id, javascript);
        }
        // The types of the parameters: without an annotation a parameter carries no type, so
        // the groups of parameters that travel together cannot be seen.
        map.put("CLUMP_PARAMS", javascript);
        // Go: the structure is registered as a class of the model, so the measure of the
        // structure never fires.
        map.put("IS_STRUCT", List.of("go"));
        // Go and Rust: the export mark of a type is not read. Go writes a type that is
        // exported with a capital letter and Rust writes it with `pub`.
        map.put("IS_EXPORTED", List.of("go", "rust"));
        // Rust: the `use` declarations are not recorded, so the imports that nothing uses
        // cannot be seen.
        map.put("UNUSED_IMPORTS", List.of("rust"));
        return map;
    }

    /**
     * The measures whose number the frontend of a language gets wrong.
     *
     * <p>Each entry is a measure of the registry and the languages it is unreliable in.
     */
    private static Map<String, List<String>> unreliable() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        // Python: the global accesses are found by a text scan of the body of the member,
        // and the scan mistakes an attribute of the own type for a read of the global
        // variable of the same name, and misses the read that a `global` declaration
        // writes down.
        List<String> python = List.of("python");
        map.put("GAGD", python);
        map.put("GLOBAL_ACCESSES", python);
        map.put("CROSS_PACKAGE_GLOBAL_ACCESSES", python);
        return map;
    }

    /** The measures a language has no use for. */
    private static final Map<String, List<String>> NOT_APPLICABLE_MEASURES = notApplicable();

    /** The measures the tool cannot read all of in a language. */
    private static final Map<String, List<String>> DEGRADED_MEASURES = degraded();

    /** The measures whose number the frontend of a language gets wrong. */
    private static final Map<String, List<String>> UNRELIABLE_MEASURES = unreliable();

    /** The models of the shapes program, one per language. */
    private static final Map<String, SystemModel> SHAPES = buildModels("shapes");

    /** The models of the cross program; Rust has no sample of that program. */
    private static final Map<String, SystemModel> CROSS = buildModels("cross");

    /** The models of the little programs that hold one fact each. */
    private static final Map<String, SystemModel> FACTS = buildModels("facts");

    private static Map<String, SystemModel> buildModels(String corpus) {
        Map<String, SystemModel> models = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            Path root = Path.of("src", "test", "resources", corpus, language);
            if (!Files.exists(root)) {
                continue;
            }
            SourceFrontend frontend = FrontendRegistry.find(language).orElseThrow(
                    () -> new IllegalStateException("the frontend of " + language + " is missing"));
            models.put(language, frontend.parse(ParseRequest.ofSources(List.of(root))));
        }
        return models;
    }

    /** The verdict of a measure of the registry in a language. */
    private static String verdict(String id, String language) {
        if (NOT_APPLICABLE_MEASURES.getOrDefault(id, List.of()).contains(language)) {
            return NOT_APPLICABLE;
        }
        if (DEGRADED_MEASURES.getOrDefault(id, List.of()).contains(language)) {
            return DEGRADED;
        }
        if (UNRELIABLE_MEASURES.getOrDefault(id, List.of()).contains(language)) {
            return UNRELIABLE;
        }
        return FULL;
    }

    /** The ids of the registry, in the order of the registry. */
    private static List<String> idsOfRegistry() {
        Set<String> ids = new LinkedHashSet<>();
        for (MetricCalculator<?, ?> calculator : REGISTRY.calculators()) {
            ids.add(calculator.id());
        }
        return List.copyOf(ids);
    }

    /** The number of the members of a model, and of the calls they make. */
    private static int callsOf(SystemModel model) {
        int calls = 0;
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                calls += member.calledMethods().size();
            }
        }
        return calls;
    }

    /** The number of the global variables of the packages of a model. */
    private static int globalsOf(SystemModel model) {
        int globals = 0;
        for (PackageNode pkg : model.packages()) {
            globals += pkg.fields().size();
        }
        return globals;
    }

    /** The number of the edges of the hierarchy of the classes of a model. */
    private static int classEdgesOf(SystemModel model) {
        int edges = 0;
        for (TypeNode type : model.types()) {
            for (TypeNode superType : type.superTypes()) {
                if (superType.kind() != TypeKind.INTERFACE && superType.kind() != TypeKind.ANNOTATION) {
                    edges++;
                }
            }
        }
        return edges;
    }

    /** The type of a name in a model, or null when the model holds no such type. */
    private static TypeNode typeNamed(SystemModel model, String simpleName) {
        for (TypeNode type : model.types()) {
            if (type.simpleName().equals(simpleName)) {
                return type;
            }
        }
        return null;
    }

    @Test
    @DisplayName("every measure of the registry has a verdict in every language")
    void everyMeasureOfTheRegistryHasAVerdictInEveryLanguage() {
        List<String> ids = idsOfRegistry();
        assertEquals(105, ids.size(), "the number of the ids of the registry");
        for (String id : ids) {
            for (String language : LANGUAGES) {
                String verdict = verdict(id, language);
                assertTrue(FULL.equals(verdict) || DEGRADED.equals(verdict)
                                || NOT_APPLICABLE.equals(verdict) || UNRELIABLE.equals(verdict),
                        "the verdict of " + id + " in " + language);
            }
        }
        Set<String> named = new LinkedHashSet<>();
        named.addAll(NOT_APPLICABLE_MEASURES.keySet());
        named.addAll(DEGRADED_MEASURES.keySet());
        named.addAll(UNRELIABLE_MEASURES.keySet());
        for (String id : named) {
            assertTrue(ids.contains(id), "the measure " + id + " of the maps is not in the registry");
        }
        for (Map.Entry<String, List<String>> entry : NOT_APPLICABLE_MEASURES.entrySet()) {
            for (String language : entry.getValue()) {
                assertTrue(LANGUAGES.contains(language), "the language " + language);
                assertEquals(NOT_APPLICABLE, verdict(entry.getKey(), language));
            }
        }
        for (Map.Entry<String, List<String>> entry : UNRELIABLE_MEASURES.entrySet()) {
            for (String language : entry.getValue()) {
                assertTrue(LANGUAGES.contains(language), "the language " + language);
                assertEquals(UNRELIABLE, verdict(entry.getKey(), language));
                assertFalse(NOT_APPLICABLE_MEASURES.getOrDefault(entry.getKey(), List.of()).contains(language),
                        "the measure " + entry.getKey() + " is unreliable and not applicable in " + language);
            }
        }
        for (Map.Entry<String, List<String>> entry : DEGRADED_MEASURES.entrySet()) {
            for (String language : entry.getValue()) {
                assertTrue(LANGUAGES.contains(language), "the language " + language);
                assertEquals(DEGRADED, verdict(entry.getKey(), language));
                assertFalse(NOT_APPLICABLE_MEASURES.getOrDefault(entry.getKey(), List.of()).contains(language),
                        "the measure " + entry.getKey() + " is degraded and not applicable in " + language);
            }
        }
    }

    @Test
    @DisplayName("the numbers of the verdicts are the ones the audit writes down")
    void theNumbersOfTheVerdictsAreTheOnesTheAuditWritesDown() {
        Map<String, int[]> expected = new LinkedHashMap<>();
        expected.put("java", new int[] {99, 0, 6, 0});
        expected.put("python", new int[] {98, 0, 4, 3});
        expected.put("cxx", new int[] {102, 0, 3, 0});
        expected.put("typescript", new int[] {105, 0, 0, 0});
        expected.put("javascript", new int[] {65, 34, 6, 0});
        expected.put("arkts", new int[] {105, 0, 0, 0});
        expected.put("kotlin", new int[] {103, 0, 2, 0});
        expected.put("go", new int[] {89, 2, 14, 0});
        expected.put("rust", new int[] {91, 2, 12, 0});
        for (String language : LANGUAGES) {
            int full = 0;
            int degraded = 0;
            int notApplicable = 0;
            int unreliable = 0;
            for (String id : idsOfRegistry()) {
                String verdict = verdict(id, language);
                if (FULL.equals(verdict)) {
                    full++;
                } else if (DEGRADED.equals(verdict)) {
                    degraded++;
                } else if (NOT_APPLICABLE.equals(verdict)) {
                    notApplicable++;
                } else {
                    unreliable++;
                }
            }
            int[] want = expected.get(language);
            assertEquals(want[0], full, "the number of the full measures in " + language);
            assertEquals(want[1], degraded, "the number of the degraded measures in " + language);
            assertEquals(want[2], notApplicable, "the number of the measures that do not apply in " + language);
            assertEquals(want[3], unreliable, "the number of the measures that are unreliable in " + language);
        }
    }
    @Test
    @DisplayName("the language that has no global variable holds none, and the others hold one")
    void theLanguageThatHasNoGlobalVariableHoldsNone() {
        assertEquals(0, globalsOf(SHAPES.get("java")), "the global variables of Java");
        for (String language : LANGUAGES) {
            if (language.equals("java")) {
                continue;
            }
            assertTrue(globalsOf(SHAPES.get(language)) > 0, "the global variables of " + language);
        }
    }

    @Test
    @DisplayName("the languages that have no class inheritance hold no edge of the hierarchy of the classes")
    void theLanguagesThatHaveNoClassInheritanceHoldNoEdge() {
        assertEquals(0, classEdgesOf(SHAPES.get("go")), "the class edges of Go");
        assertEquals(0, classEdgesOf(SHAPES.get("rust")), "the class edges of Rust");
        for (String language : LANGUAGES) {
            if (language.equals("go") || language.equals("rust")) {
                continue;
            }
            assertTrue(classEdgesOf(SHAPES.get(language)) > 0, "the class edges of " + language);
        }
    }

    @Test
    @DisplayName("the language that cannot resolve the receiver resolves fewer calls than the others")
    void theLanguageThatCannotResolveTheReceiverResolvesFewerCalls() {
        int java = callsOf(SHAPES.get("java"));
        for (String language : LANGUAGES) {
            if (language.equals("javascript")) {
                continue;
            }
            assertEquals(java, callsOf(SHAPES.get(language)), "the calls of " + language);
        }
        assertTrue(callsOf(SHAPES.get("javascript")) < java, "the calls of JavaScript");
    }

    @Test
    @DisplayName("the structure of Go is registered as a class of the model")
    void theStructureOfGoIsRegisteredAsAClass() {
        TypeNode holder = typeNamed(FACTS.get("go"), "Holder");
        assertNotNull(holder, "the type Holder of the Go sample");
        assertEquals(TypeKind.CLASS, holder.kind(), "the kind of the structure of Go");
    }

    @Test
    @DisplayName("the export mark of a type is read by the TypeScript family alone")
    void theExportMarkOfATypeIsReadByTheTypeScriptFamilyAlone() {
        TypeNode typescript = typeNamed(FACTS.get("typescript"), "Holder");
        assertNotNull(typescript, "the type Holder of the TypeScript sample");
        assertTrue(typescript.isExported(), "the export mark of the TypeScript sample");
        TypeNode java = typeNamed(FACTS.get("java"), "Holder");
        assertNotNull(java, "the type Holder of the Java sample");
        assertFalse(java.isExported(), "the export mark of the Java sample");
        TypeNode go = typeNamed(FACTS.get("go"), "Holder");
        assertNotNull(go, "the type Holder of the Go sample");
        assertFalse(go.isExported(), "the export mark of the Go sample");
        TypeNode rust = typeNamed(FACTS.get("rust"), "Holder");
        assertNotNull(rust, "the type Holder of the Rust sample");
        assertFalse(rust.isExported(), "the export mark of the Rust sample");
    }

    @Test
    @DisplayName("the enumeration of Python is a class of the model")
    void theEnumerationOfPythonIsAClass() {
        TypeNode color = typeNamed(FACTS.get("python"), "Color");
        assertNotNull(color, "the type Color of the Python sample");
        assertEquals(TypeKind.CLASS, color.kind(), "the kind of the enumeration of Python");
    }

    @Test
    @DisplayName("the imports of Java are recorded and the use declarations of Rust are not")
    void theImportsOfJavaAreRecordedAndTheUseDeclarationsOfRustAreNot() {
        TypeNode java = typeNamed(FACTS.get("java"), "Holder");
        assertNotNull(java, "the type Holder of the Java sample");
        assertFalse(java.unusedImports().isEmpty(), "the unused imports of the Java sample");
        TypeNode rust = typeNamed(FACTS.get("rust"), "Holder");
        assertNotNull(rust, "the type Holder of the Rust sample");
        assertTrue(rust.unusedImports().isEmpty(), "the unused imports of the Rust sample");
    }
    /** The measures that the programs of the audit never reach in a language. */
    private static Set<String> neverFiring(String language) {
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (String id : idsOfRegistry()) {
            seen.put(id, Boolean.FALSE);
        }
        List<SystemModel> models = new ArrayList<>();
        if (SHAPES.containsKey(language)) {
            models.add(SHAPES.get(language));
        }
        if (CROSS.containsKey(language)) {
            models.add(CROSS.get(language));
        }
        for (SystemModel model : models) {
            MetricContext context = new MetricContext(model);
            List<ModelEntity> entities = new ArrayList<>();
            entities.add(new SystemEntity(model));
            entities.addAll(model.packages());
            entities.addAll(model.types());
            for (TypeNode type : model.types()) {
                entities.addAll(type.members());
            }
            for (String id : idsOfRegistry()) {
                for (ModelEntity entity : entities) {
                    MetricCalculator<?, ?> calculator = REGISTRY.find(id, entity);
                    if (calculator == null) {
                        continue;
                    }
                    double value = context.computeUnchecked(calculator, entity);
                    if (value != 0.0) {
                        seen.put(id, Boolean.TRUE);
                        break;
                    }
                }
            }
        }
        Set<String> never = new TreeSet<>();
        for (Map.Entry<String, Boolean> entry : seen.entrySet()) {
            if (!entry.getValue()) {
                never.add(entry.getKey());
            }
        }
        return never;
    }

    @Test
    @DisplayName("the measures that the programs of the audit never exercise are the ones it writes down")
    void theMeasuresThatTheProgramsOfTheAuditNeverExerciseAreTheOnesItWritesDown() {
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("java", 20);
        expected.put("python", 23);
        expected.put("cxx", 18);
        expected.put("typescript", 17);
        expected.put("javascript", 32);
        expected.put("arkts", 16);
        expected.put("kotlin", 16);
        expected.put("go", 25);
        expected.put("rust", 33);
        Set<String> inEveryLanguage = null;
        for (String language : LANGUAGES) {
            Set<String> never = neverFiring(language);
            assertEquals(expected.get(language).intValue(), never.size(),
                    "the number of the measures that " + language + " never reaches");
            if (inEveryLanguage == null) {
                inEveryLanguage = new TreeSet<>(never);
            } else {
                inEveryLanguage.retainAll(never);
            }
        }
        Set<String> universal = new TreeSet<>(List.of("CHAIN_LENGTH", "CLUMP_PARAMS", "CPFD",
                "CROSS_PACKAGE_GLOBAL_ACCESSES", "DUP_LINES", "DUP_LINES_SIBLING", "DUP_RATIO",
                "INHERITED_USED", "NSTATIC", "SHARED_ATTRIBUTES", "SYS_DUPLICATION",
                "SYS_FREE_FUNCTIONS"));
        assertEquals(universal, inEveryLanguage, "the measures that no language of the audit reaches");
    }
    @Test
    @DisplayName("the documentation of the audit holds the matrix of this test")
    void theDocumentationOfTheAuditHoldsTheMatrixOfThisTest() throws Exception {
        Path doc = Path.of("..", "docs", "en", "metric-capability-audit.md");
        assertTrue(Files.exists(doc), "the document of the capability audit");
        List<String> lines = Files.readAllLines(doc);
        List<String> ids = idsOfRegistry();
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines) {
            if (!line.startsWith("|")) {
                continue;
            }
            String[] cells = line.split("\\|");
            // The split drops the empty last cell of the row, so a row of the
            // matrix - the measure and the nine languages - has eleven cells.
            if (cells.length < 11) {
                continue;
            }
            String id = cells[1].trim().replace("`", "");
            if (!ids.contains(id)) {
                continue;
            }
            List<String> verdicts = new ArrayList<>();
            for (int index = 2; index < 11; index++) {
                verdicts.add(cells[index].trim());
            }
            rows.put(id, verdicts);
        }
        assertEquals(ids.size(), rows.size(), "the number of the measures in the matrix of the documentation");
        for (String id : ids) {
            List<String> verdicts = rows.get(id);
            assertNotNull(verdicts, "the measure " + id + " in the matrix of the documentation");
            for (int index = 0; index < LANGUAGES.size(); index++) {
                assertEquals(verdict(id, LANGUAGES.get(index)), verdicts.get(index),
                        "the verdict of " + id + " in " + LANGUAGES.get(index)
                                + " in the documentation");
            }
        }
    }
}