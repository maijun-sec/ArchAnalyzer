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

package io.github.maijunsec.archanalyzer.core.model;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The merge of the models of several languages.
 *
 * <p>A system that spans several languages is one system, so one run has to
 * measure it as one: the models of the languages are merged into one model,
 * and the analysis measures the whole of it at once.
 *
 * <p>The fixture holds two models that name their packages and their types
 * the same way, because that is the case the merge has to survive: two
 * languages may call a type the same name, and a model that holds two types
 * of the same name measures neither of them.
 */
class ModelMergerTest {

    @Test
    @DisplayName("a model of one language is not changed")
    void aModelOfOneLanguageIsNotChanged() {
        SystemModel java = model("java");

        SystemModel merged = ModelMerger.merge(List.of(java));

        assertSame(java, merged, "a run of one language changes nothing");
        assertEquals("java", merged.language());
        assertEquals(List.of("com.example.core.Service", "com.example.app.Client"),
                fqns(merged), "the names of the entities are the names they had");
    }

    @Test
    @DisplayName("no model at all is an empty model")
    void noModelAtAllIsAnEmptyModel() {
        SystemModel merged = ModelMerger.merge(List.of());

        assertTrue(merged.types().isEmpty(), "the model holds nothing");
        assertTrue(merged.packages().isEmpty(), "the model holds no package");
    }

    @Test
    @DisplayName("every language gets a namespace of its own")
    void everyLanguageGetsANamespaceOfItsOwn() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        assertEquals(List.of(
                        "java.com.example.core.Service",
                        "java.com.example.app.Client",
                        "typescript.com.example.core.Service",
                        "typescript.com.example.app.Client"),
                fqns(merged),
                "the types of the two languages do not overwrite each other");
        assertEquals(4, merged.packages().size(), "the packages of both languages are there");
        assertEquals(List.of("java", "typescript"), merged.languages(),
                "the model knows the languages it holds");
    }

    @Test
    @DisplayName("an entity knows the language it was written in")
    void anEntityKnowsTheLanguageItWasWrittenIn() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        TypeNode service = merged.typeByFqn("typescript.com.example.core.Service").orElseThrow();
        assertEquals("typescript", merged.languageOf(service),
                "the entity of the merged model knows its language");
        TypeNode javaService = merged.typeByFqn("java.com.example.core.Service").orElseThrow();
        assertEquals("java", merged.languageOf(javaService));
    }

    @Test
    @DisplayName("the relations of the languages survive the merge")
    void theRelationsOfTheLanguagesSurviveTheMerge() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        assertEquals(2, merged.relations().size(),
                "the relation of every language is there");
        for (Relation relation : merged.relations()) {
            assertTrue(relation.source().fqn().startsWith(
                            relation.source().fqn().substring(0,
                                    relation.source().fqn().indexOf('.')) + "."),
                    "the relation points at the entities of one language");
            assertEquals(merged.languageOf(relation.source()),
                    merged.languageOf(relation.target()),
                    "the ends of a relation belong to the same language");
        }
    }

    @Test
    @DisplayName("the references of the languages are counted together")
    void theReferencesOfTheLanguagesAreCountedTogether() {
        SystemModel java = model("java");
        SystemModel typescript = model("typescript");

        SystemModel merged = ModelMerger.merge(List.of(java, typescript));

        assertEquals(java.totalReferences() + typescript.totalReferences(),
                merged.totalReferences(), "the references of the system are the references of the languages");
        assertEquals(java.unresolvedReferences() + typescript.unresolvedReferences(),
                merged.unresolvedReferences());
        assertEquals(java.referenceCounts(ReferenceKind.TYPE).total()
                        + typescript.referenceCounts(ReferenceKind.TYPE).total(),
                merged.referenceCounts(ReferenceKind.TYPE).total(),
                "the counts of every kind are counted together as well");
    }

    @Test
    @DisplayName("the measures of the merged model cover both languages")
    void theMeasuresOfTheMergedModelCoverBothLanguages() {
        SystemModel java = model("java");
        SystemModel typescript = model("typescript");

        AnalysisResult merged = new Analyzer(List.of()).analyze(
                ModelMerger.merge(List.of(java, typescript)));
        AnalysisResult alone = new Analyzer(List.of()).analyze(java);
        AnalysisResult other = new Analyzer(List.of()).analyze(typescript);

        assertEquals(alone.pyramid().packages() + other.pyramid().packages(),
                merged.pyramid().packages(), "the packages of both languages are measured");
        assertEquals(alone.pyramid().classes() + other.pyramid().classes(),
                merged.pyramid().classes(), "the types of both languages are measured");
        assertEquals(alone.pyramid().methods() + other.pyramid().methods(),
                merged.pyramid().methods(), "the members of both languages are measured");
        assertEquals(alone.pyramid().linesOfCode() + other.pyramid().linesOfCode(),
                merged.pyramid().linesOfCode(),
                "the lines of code of both languages are measured");
    }

    @Test
    @DisplayName("a rule of a language is applied to that language only")
    void aRuleOfALanguageIsAppliedToThatLanguageOnly() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        AnalysisResult result = new Analyzer(rules("java", "JAVA_ONLY")).analyze(merged);

        assertEquals(2, result.flaws().size(),
                "the rule of the language fires on the types of that language only");
        for (var flaw : result.flaws()) {
            assertTrue(flaw.entityFqn().startsWith("java."),
                    "the finding is in the language of the rule: " + flaw.entityFqn());
        }
    }

    @Test
    @DisplayName("a rule of no language is applied to every language")
    void aRuleOfNoLanguageIsAppliedToEveryLanguage() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        AnalysisResult result = new Analyzer(rules(null, "EVERY_LANGUAGE")).analyze(merged);

        assertEquals(4, result.flaws().size(),
                "the rule of no language fires on the types of every language");
    }

    @Test
    @DisplayName("a merged model that was written out and read back keeps its languages")
    void aMergedModelThatWasWrittenOutAndReadBackKeepsItsLanguages() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        SystemModel read = ModelImporter.importModel(ModelExporter.export(merged));

        TypeNode service = read.typeByFqn("typescript.com.example.core.Service").orElseThrow();
        assertEquals("typescript", read.languageOf(service),
                "the entity of the model that was read back knows its language");
        TypeNode javaService = read.typeByFqn("java.com.example.core.Service").orElseThrow();
        assertEquals("java", read.languageOf(javaService));
    }

    /** The names of the types of a model, in the order of the model. */
    private static List<String> fqns(SystemModel model) {
        return model.types().stream().map(TypeNode::fqn).toList();
    }

    /**
     * A rule that fires on every type, of the given language or of none.
     *
     * @param language the language of the rule, null for a rule of no language
     * @param id       the id of the rule
     * @return the rule
     */
    private static List<Rule> rules(String language, String id) {
        String yaml = """
                rules:
                  - id: %s
                    name: Rule of a language
                    scope: TYPE
                    condition: "wmc >= 1"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: none
                """.formatted(id);
        List<Rule> loaded = RuleLoader.load(new StringReader(yaml), Baseline.empty());
        assertNotNull(loaded);
        if (language == null) {
            return loaded;
        }
        return loaded.stream().map(rule -> rule.withLanguage(language)).toList();
    }

    /**
     * The model of a language: two packages that hold the same names in
     * every language, and a type that uses another one.
     *
     * @param language the id of the language
     * @return the model
     */
    private static SystemModel model(String language) {
        SystemModel model = new SystemModel("polyglot-fixture", language, CommentStyle.C_LIKE);

        PackageNode core = new PackageNode("com.example.core", "core",
                PackageNode.Kind.PACKAGE, null, "core/Service.java", 1, 40);
        PackageNode app = new PackageNode("com.example.app", "app",
                PackageNode.Kind.PACKAGE, null, "app/Client.java", 1, 40);
        model.addPackage(core);
        model.addPackage(app);

        TypeNode service = new TypeNode("com.example.core.Service", "Service",
                TypeKind.CLASS, false, core, "core/Service.java", 1, 40);
        TypeNode client = new TypeNode("com.example.app.Client", "Client",
                TypeKind.CLASS, false, app, "app/Client.java", 1, 40);
        model.addType(service);
        model.addType(client);
        core.addType(service);
        app.addType(client);

        service.addMember(new BehaviouralNode("com.example.core.Service.run", "run",
                service, core, "core/Service.java", 3, 5, 1, 3, 3, false, false, true));
        service.addMember(new BehaviouralNode("com.example.core.Service.helper", "helper",
                service, core, "core/Service.java", 7, 9, 1, 3, 3, false, false, true));
        client.addMember(new BehaviouralNode("com.example.app.Client.call", "call",
                client, app, "app/Client.java", 3, 5, 1, 3, 3, false, false, true));

        model.addRelation(new Relation(RelationKind.REFER, client, service));

        model.countReference(ReferenceKind.TYPE, true);
        model.countReference(ReferenceKind.TYPE, false);
        model.countReference(ReferenceKind.CALL, true);
        return model;
    }
}
