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

package io.github.maijunsec.archanalyzer.core.insight;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads the question of an insight query.
 *
 * <p>Grammar:
 * <pre>
 *   query      := subject condition
 *   subject    := 'edge' | 'entity'
 *   condition  := orExpr
 *   orExpr     := andExpr ( 'or' andExpr )*
 *   andExpr    := unary ( 'and' unary )*
 *   unary      := 'not' unary | grouped
 *   grouped    := '(' condition ')'
 *   comparison := field operator value
 *   field      := NAME
 *   operator   := '==' | '!=' | '=~' | 'contains' | 'startsWith'
 *               | '>' | '>=' | '<' | '<='
 *   value      := '"' TEXT '"' | '/' REGEX '/' | NUMBER | 'true' | 'false' | NAME
 * </pre>
 *
 * <p>The parser knows nothing about the fields it reads: which fields exist
 * is decided when the query runs, because the fields of an entity are the
 * measures of the project under analysis. A field that does not exist is an
 * error with the list of the fields that do, never a silent match of
 * nothing.
 */
public final class InsightQueryParser {

    private final String source;
    private final List<String> tokens;
    private int position;

    private InsightQueryParser(String source) {
        this.source = source;
        this.tokens = tokenize(source);
    }

    /** Reads a query. */
    public static InsightQuery parse(String source) {
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("the query is empty");
        }
        InsightQueryParser parser = new InsightQueryParser(source);
        InsightQuery.Subject subject = parser.parseSubject();
        List<InsightQuery.Condition> conditions = new ArrayList<>();
        conditions.add(parser.parseOr());
        if (parser.position < parser.tokens.size()) {
            throw new IllegalArgumentException("unexpected token '"
                    + parser.tokens.get(parser.position) + "' in: " + source);
        }
        return new InsightQuery(subject, conditions, source.trim());
    }

    private static List<String> tokenize(String source) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '"' || c == '\'') {
                int end = source.indexOf(c, i + 1);
                if (end < 0) {
                    throw new IllegalArgumentException("the text is not closed in: " + source);
                }
                tokens.add("\"" + source.substring(i + 1, end) + "\"");
                i = end + 1;
            } else if (c == '/') {
                int end = source.indexOf('/', i + 1);
                if (end < 0) {
                    throw new IllegalArgumentException("the pattern is not closed in: " + source);
                }
                tokens.add("/" + source.substring(i + 1, end) + "/");
                i = end + 1;
            } else if (Character.isDigit(c)) {
                int start = i;
                while (i < n && (Character.isDigit(source.charAt(i)) || source.charAt(i) == '.')) {
                    i++;
                }
                tokens.add(source.substring(start, i));
            } else if (Character.isLetter(c) || c == '_' || c == '$') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(source.charAt(i))
                        || source.charAt(i) == '_' || source.charAt(i) == '$'
                        || source.charAt(i) == '.')) {
                    i++;
                }
                tokens.add(source.substring(start, i));
            } else if (c == '=' && i + 1 < n && (source.charAt(i + 1) == '=' || source.charAt(i + 1) == '~')) {
                tokens.add(source.substring(i, i + 2));
                i += 2;
            } else if (c == '!' && i + 1 < n && source.charAt(i + 1) == '=') {
                tokens.add("!=");
                i += 2;
            } else if (c == '>' || c == '<') {
                if (i + 1 < n && source.charAt(i + 1) == '=') {
                    tokens.add(source.substring(i, i + 2));
                    i += 2;
                } else {
                    tokens.add(String.valueOf(c));
                    i++;
                }
            } else if (c == '(' || c == ')') {
                tokens.add(String.valueOf(c));
                i++;
            } else {
                throw new IllegalArgumentException("illegal character '" + c + "' in: " + source);
            }
        }
        return tokens;
    }

    private InsightQuery.Subject parseSubject() {
        String token = peek();
        if (token == null) {
            throw new IllegalArgumentException("the query is empty");
        }
        String lower = token.toLowerCase(Locale.ROOT);
        if ("edge".equals(lower)) {
            position++;
            return InsightQuery.Subject.EDGE;
        }
        if ("entity".equals(lower)) {
            position++;
            return InsightQuery.Subject.ENTITY;
        }
        throw new IllegalArgumentException("a query starts with 'edge' or 'entity', not with '"
                + token + "'");
    }

    private InsightQuery.Condition parseOr() {
        InsightQuery.Condition left = parseAnd();
        while (peekIs("or")) {
            position++;
            left = new InsightQuery.Condition.Logical("or", left, parseAnd());
        }
        return left;
    }

    private InsightQuery.Condition parseAnd() {
        InsightQuery.Condition left = parseUnary();
        while (peekIs("and")) {
            position++;
            left = new InsightQuery.Condition.Logical("and", left, parseUnary());
        }
        return left;
    }

    private InsightQuery.Condition parseUnary() {
        if (peekIs("not")) {
            position++;
            return new InsightQuery.Condition.Negation(parseUnary());
        }
        if (peekIs("(")) {
            position++;
            InsightQuery.Condition nested = parseOr();
            expect(")");
            return nested;
        }
        return parseComparison();
    }

    private InsightQuery.Condition parseComparison() {
        String field = peek();
        if (field == null) {
            throw new IllegalArgumentException("the query ends where a field was expected: " + source);
        }
        position++;
        String operatorToken = peek();
        if (operatorToken == null) {
            throw new IllegalArgumentException("the query ends where an operator was expected: " + source);
        }
        InsightQuery.Operator operator = operatorOf(operatorToken);
        if (operator == null) {
            throw new IllegalArgumentException("unknown operator '" + operatorToken + "' in: " + source);
        }
        position++;
        String valueToken = peek();
        if (valueToken == null) {
            throw new IllegalArgumentException("the query ends where a value was expected: " + source);
        }
        position++;
        return new InsightQuery.Condition.Comparison(field, operator, valueOf(valueToken));
    }

    /** The operator a token names, or null when it names none. */
    private static InsightQuery.Operator operatorOf(String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        if ("contains".equals(lower)) {
            return InsightQuery.Operator.CONTAINS;
        }
        if ("startswith".equals(lower)) {
            return InsightQuery.Operator.STARTS_WITH;
        }
        for (InsightQuery.Operator operator : InsightQuery.Operator.values()) {
            if (operator.symbol().equals(token)) {
                return operator;
            }
        }
        return null;
    }

    /** The value a token carries. */
    private static InsightQuery.Value valueOf(String token) {
        if (token.startsWith("\"") && token.endsWith("\"")) {
            return new InsightQuery.Value.Text(token.substring(1, token.length() - 1));
        }
        if (token.startsWith("/") && token.endsWith("/")) {
            return new InsightQuery.Value.Pattern(token.substring(1, token.length() - 1));
        }
        if (token.matches("-?\\d+(\\.\\d+)?")) {
            return new InsightQuery.Value.Number(Double.parseDouble(token));
        }
        if ("true".equalsIgnoreCase(token)) {
            return new InsightQuery.Value.Flag(true);
        }
        if ("false".equalsIgnoreCase(token)) {
            return new InsightQuery.Value.Flag(false);
        }
        return new InsightQuery.Value.Text(token);
    }

    private void expect(String token) {
        if (!peekIs(token)) {
            throw new IllegalArgumentException("expected '" + token + "' in: " + source);
        }
        position++;
    }

    private boolean peekIs(String token) {
        String peeked = peek();
        return peeked != null && peeked.equalsIgnoreCase(token);
    }

    private String peek() {
        return position < tokens.size() ? tokens.get(position) : null;
    }
}
