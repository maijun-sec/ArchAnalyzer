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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * The modules of CommonJS and the barrels of TypeScript are imports too.
 *
 * <p>A project that is written in the CommonJS way hands its types out
 * with an assignment to `module.exports` or to `exports`, and it reaches
 * the modules it needs with a call of `require`. A frontend that knows
 * only the syntax of the ES modules sees neither: the types of such a
 * project are not exposed, so no member of another module may use them,
 * and the criterion of the underutilised interface never fires on them.
 *
 * <p>A barrel hands out the names of another module with an export
 * declaration that names it, and the file that imports the barrel reaches
 * the module the barrel names. The import of the barrel is an import of
 * the module behind it.
 */
class TypeScriptCommonJsTest {

    private static final Path COMMON_JS = Path.of("src", "test", "resources", "commonjs");
    private static final Path COMMON_JS_GAP = Path.of("src", "test", "resources", "commonjsgap");
    private static final Path RE_EXPORT = Path.of("src", "test", "resources", "reexport");

    private SystemModel javaScript() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(COMMON_JS)));
    }

    private SystemModel typeScript() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(RE_EXPORT)));
    }

    @Test
    @DisplayName("the CommonJS export is a fact of the model")
    void theCommonJsExportIsAFact() {
        SystemModel model = javaScript();

        assertTrue(model.typeByFqn("src.domain.Order").orElseThrow().isExported(),
                "the file hands the order out with module.exports");
        assertTrue(model.typeByFqn("src.ui.Page").orElseThrow().isExported(),
                "the file hands the page out with module.exports");
    }

    @Test
    @DisplayName("the call of require is an import of the module it names")
    void theRequireIsAnImport() {
        SystemModel model = javaScript();

        assertTrue(hasRelation(model, RelationKind.REFER,
                        "src.ui.Page.render(0)", "src.domain.Order"),
                "the model does not couple the page to the type of the order");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "src.ui.Page.render(0)", "src.domain.Order.total(0)"),
                "the model does not call the method of the order");
    }

    @Test
    @DisplayName("a name that a call of require binds and nothing uses is an unused import")
    void theUnusedRequireIsAnUnusedImport() {
        SystemModel model = javaScript();

        assertEquals(List.of("Order"),
                model.typeByFqn("src.ui.Lonely").orElseThrow().unusedImports(),
                "the page reaches nothing of the order it names");
        assertEquals(List.of(),
                model.typeByFqn("src.ui.Page").orElseThrow().unusedImports(),
                "the page uses the order it names");
    }

    @Test
    @DisplayName("a barrel reaches the module it hands out")
    void theBarrelReachesTheModule() {
        SystemModel model = typeScript();

        assertTrue(hasRelation(model, RelationKind.REFER,
                        "src.ui.page(0)", "src.domain.Order"),
                "the model does not couple the page to the type behind the barrel");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "src.ui.page(0)", "src.domain.Order.total(0)"),
                "the model does not call the method behind the barrel");
    }

    @Test
    @DisplayName("the import equals of TypeScript is an import too")
    void theImportEqualsIsAnImport() {
        SystemModel model = typeScript();

        assertTrue(hasRelation(model, RelationKind.REFER,
                        "src.ui.legacyPage(0)", "src.domain.Legacy"),
                "the model does not couple the page to the legacy record");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "src.ui.legacyPage(0)", "src.domain.Legacy.total(0)"),
                "the model does not call the method of the legacy record");
        assertTrue(model.typeByFqn("src.domain.Legacy").orElseThrow().isExported(),
                "the file hands the legacy record out with an export assignment");
    }

    @Test
    @DisplayName("a name that the module does not hand out is a gap of the model")
    void theNameTheModuleDoesNotHandOutIsAGap() {
        SystemModel model = new JavaScriptFrontend()
                .parse(ParseRequest.ofSources(List.of(COMMON_JS_GAP)));

        assertEquals(1, model.unresolvedReferences(),
                "the model does not account for the name the module does not hand out");
        assertEquals(0.0, model.resolutionRatio(), 1e-9,
                "the model says that it holds everything it names");
    }

    @Test
    @DisplayName("the model of a project of CommonJS holds no gap")
    void theModelHoldsNoGap() {
        SystemModel model = javaScript();

        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
