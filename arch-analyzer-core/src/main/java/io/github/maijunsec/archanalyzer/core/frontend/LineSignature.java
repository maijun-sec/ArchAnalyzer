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

import java.util.Locale;

/**
 * The signature of a line of source code.
 *
 * <p>Two lines that differ only in the names of their identifiers and in the
 * values of their literals describe the same computation. Reducing a line to
 * such a signature makes it possible to recognise copied code, which is what
 * the duplication criteria need.
 *
 * <p>The reduction is deliberately simple, because a wrong match is worse than
 * a missed one: every identifier becomes {@code i}, every literal becomes
 * {@code n}, and the punctuation is kept, because it carries the shape of the
 * statement.
 */
public final class LineSignature {

    private LineSignature() {
    }

    /**
     * The signature of one line.
     *
     * @param line the text of the line
     * @return the signature, or an empty string when the line carries no code
     */
    public static String of(String line) {
        if (line == null) {
            return "";
        }
        StringBuilder signature = new StringBuilder();
        int index = 0;
        int length = line.length();
        while (index < length) {
            char c = line.charAt(index);
            if (Character.isLetter(c) || c == '_') {
                int start = index;
                while (index < length) {
                    char n = line.charAt(index);
                    if (!Character.isLetterOrDigit(n) && n != '_') {
                        break;
                    }
                    index++;
                }
                signature.append('i');
                if (index - start > 1) {
                    signature.append(index - start);
                }
            } else if (Character.isDigit(c)) {
                while (index < length && Character.isDigit(line.charAt(index))) {
                    index++;
                }
                signature.append('n');
            } else if (Character.isWhitespace(c)) {
                index++;
            } else {
                signature.append(c);
                index++;
            }
        }
        return signature.toString().toLowerCase(Locale.ROOT);
    }

    /**
     * The signature of a block of code, with the comments removed.
     *
     * @param lines the lines of the block
     * @return one signature per line that carries code
     */
    public static java.util.List<String> of(java.util.List<String> lines) {
        return of(lines, CommentStyle.C_LIKE);
    }

    /**
     * The signature of a block of code, with the comments of the language
     * removed.
     *
     * @param lines the lines of the block
     * @param style the comment syntax of the language
     * @return one signature per line that carries code
     */
    public static java.util.List<String> of(java.util.List<String> lines, CommentStyle style) {
        java.util.List<String> signatures = new java.util.ArrayList<>();
        for (String text : codeLines(lines, style)) {
            String signature = of(text);
            if (!signature.isEmpty()) {
                signatures.add(signature);
            }
        }
        return signatures;
    }

    /**
     * The signatures of the code lines of a body, without its closing brace.
     *
     * <p>The closing brace of a body is written the same way in every method
     * of every class. It carries no information about the code, and leaving it
     * in would make the duplication criteria see a copy in every pair of
     * methods that end the same way.
     *
     * @param lines the lines of the body
     * @return one signature per line that carries code
     */
    public static java.util.List<String> ofBody(java.util.List<String> lines) {
        return ofBody(lines, CommentStyle.C_LIKE);
    }

    /**
     * The signatures of the code lines of a body, without its closing brace,
     * in the comment style of the language.
     *
     * @param lines the lines of the body
     * @param style the comment syntax of the language
     * @return one signature per line that carries code
     */
    public static java.util.List<String> ofBody(java.util.List<String> lines, CommentStyle style) {
        java.util.List<String> texts = codeLines(lines, style);
        if (!texts.isEmpty()) {
            String last = texts.get(texts.size() - 1).trim();
            if (last.equals("}") || last.equals("};") || last.equals("})")) {
                texts = new java.util.ArrayList<>(texts.subList(0, texts.size() - 1));
            }
        }
        java.util.List<String> signatures = new java.util.ArrayList<>();
        for (String text : texts) {
            String signature = of(text);
            if (!signature.isEmpty()) {
                signatures.add(signature);
            }
        }
        return signatures;
    }

    /**
     * The lines of a block that carry code, with the comments removed.
     *
     * @param lines the lines of the block
     * @return the text of every line that carries code
     */
    public static java.util.List<String> codeLines(java.util.List<String> lines) {
        return codeLines(lines, CommentStyle.C_LIKE);
    }

    /**
     * The lines of a block that carry code, with the comments of the language
     * removed.
     *
     * @param lines the lines of the block
     * @param style the comment syntax of the language
     * @return the text of every line that carries code
     */
    public static java.util.List<String> codeLines(java.util.List<String> lines, CommentStyle style) {
        java.util.List<String> texts = new java.util.ArrayList<>();
        boolean inBlockComment = false;
        for (String raw : lines) {
            String text = raw == null ? "" : raw.trim();
            if (style == CommentStyle.HASH) {
                int comment = text.indexOf('#');
                if (comment >= 0) {
                    text = text.substring(0, comment).trim();
                }
                if (!text.isEmpty()) {
                    texts.add(text);
                }
                continue;
            }
            if (inBlockComment) {
                int end = text.indexOf("*/");
                if (end < 0) {
                    continue;
                }
                inBlockComment = false;
                text = text.substring(end + 2).trim();
            }
            int comment = text.indexOf("//");
            if (comment >= 0) {
                text = text.substring(0, comment).trim();
            }
            while (text.startsWith("/*")) {
                int end = text.indexOf("*/");
                if (end < 0) {
                    inBlockComment = true;
                    text = "";
                    break;
                }
                text = text.substring(end + 2).trim();
            }
            if (text.isEmpty()) {
                continue;
            }
            texts.add(text);
        }
        return texts;
    }
}
