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

import java.util.List;

/**
 * The lines of a source file that carry code.
 *
 * <p>The size of a member is measured in the lines that carry code, and both
 * frontends count them in the same way, so that the same piece of code yields
 * the same number in every language.
 */
public final class SourceLines {

    private SourceLines() {
    }

    /**
     * The number of lines of a range that carry code.
     *
     * <p>A blank line does not count, and neither does a line that holds
     * nothing but a comment. A comment that follows code on the same line
     * does not take the line away, and a block comment that covers several
     * lines is skipped as a whole.
     *
     * @param lines     the lines of the file, one entry per line
     * @param beginLine the first line of the range, counted from one
     * @param endLine   the last line of the range, counted from one
     * @return the number of lines that carry code
     */
    public static int countCodeLines(List<String> lines, int beginLine, int endLine) {
        return countCodeLines(lines, beginLine, endLine, CommentStyle.C_LIKE);
    }

    /**
     * The number of lines of a range that carry code, in the comment style
     * of the language.
     *
     * @param lines     the lines of the file, one entry per line
     * @param beginLine the first line of the range, counted from one
     * @param endLine   the last line of the range, counted from one
     * @param style     the comment syntax of the language
     * @return the number of lines that carry code
     */
    public static int countCodeLines(List<String> lines,
                                     int beginLine,
                                     int endLine,
                                     CommentStyle style) {
        if (lines == null || lines.isEmpty() || beginLine < 1) {
            return 0;
        }
        int count = 0;
        boolean inBlockComment = false;
        int last = Math.min(endLine, lines.size());
        for (int line = beginLine; line <= last; line++) {
            String text = lines.get(line - 1).trim();
            if (style == CommentStyle.HASH) {
                int comment = text.indexOf('#');
                if (comment >= 0) {
                    text = text.substring(0, comment).trim();
                }
                if (!text.isEmpty()) {
                    count++;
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
            while (text.startsWith("/*")) {
                int end = text.indexOf("*/", 2);
                if (end < 0) {
                    inBlockComment = true;
                    text = "";
                    break;
                }
                text = text.substring(end + 2).trim();
            }
            int comment = text.indexOf("//");
            if (comment >= 0) {
                text = text.substring(0, comment).trim();
            }
            if (!text.isEmpty()) {
                count++;
            }
        }
        return count;
    }
}
