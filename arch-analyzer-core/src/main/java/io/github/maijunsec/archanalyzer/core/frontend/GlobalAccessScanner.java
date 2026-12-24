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

package io.github.maijunsec.archanalyzer.core.frontend;

import io.github.maijunsec.archanalyzer.core.model.StructuralNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the global variables that a piece of code mentions.
 *
 * <p>Which variables belong to no type is a fact that only the frontend has:
 * it is the one that reads the file and sees the variables that stand at file
 * scope. The way the text is matched, though, is the same for every language,
 * so that the answer does not depend on the frontend that produced it.
 *
 * <p>A name has to appear as a whole word. A name that is part of a longer
 * identifier belongs to a different variable, and a name that only occurs in a
 * comment is a mention of the name and not of the variable.
 *
 * <p>When two globals of the project share a name, the text does not say which
 * one it reads, so neither of them is counted.
 */
public final class GlobalAccessScanner {

    private GlobalAccessScanner() {
    }

    /**
     * The global variables whose name appears in the text as a whole word.
     *
     * @param globals the global variables of the project
     * @param text    the text of a body, of a file or of a fragment
     * @return the globals that the text mentions, in the order they were given
     */
    public static Set<StructuralNode> mentioned(Collection<StructuralNode> globals, String text) {
        Set<StructuralNode> found = new LinkedHashSet<>();
        if (globals == null || globals.isEmpty() || text == null || text.isEmpty()) {
            return found;
        }
        Map<String, List<StructuralNode>> byName = new LinkedHashMap<>();
        for (StructuralNode global : globals) {
            if (global != null) {
                byName.computeIfAbsent(global.simpleName(), k -> new ArrayList<>()).add(global);
            }
        }
        for (String name : identifiers(text)) {
            List<StructuralNode> candidates = byName.get(name);
            if (candidates == null) {
                continue;
            }
            if (candidates.size() > 1) {
                // Two globals of the same name cannot be told apart: the
                // tool never guesses which one the text reads.
                continue;
            }
            found.add(candidates.get(0));
        }
        return found;
    }

    /**
     * The identifiers that the text holds, as whole words.
     *
     * <p>An identifier starts with a letter or with an underscore and goes on
     * with letters, digits and underscores. The dollar sign counts as a letter
     * here, because it is one in JavaScript and in Java.
     *
     * @param text the text to read
     * @return the names that stand in the text
     */
    public static Set<String> identifiers(String text) {
        Set<String> found = new LinkedHashSet<>();
        if (text == null || text.isEmpty()) {
            return found;
        }
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isJavaIdentifierStart(c)) {
                current.append(c);
            } else if (Character.isJavaIdentifierPart(c)) {
                current.append(c);
            } else if (current.length() > 0) {
                found.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) {
            found.add(current.toString());
        }
        return found;
    }
}
