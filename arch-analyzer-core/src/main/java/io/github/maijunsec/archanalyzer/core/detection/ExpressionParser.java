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

package io.github.maijunsec.archanalyzer.core.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A small recursive-descent parser for rule conditions.
 *
 * <p>Grammar:
 * <pre>
 *   expression  := orExpr
 *   orExpr      := andExpr ( 'or' andExpr )*
 *   andExpr     := unary ( 'and' unary )*
 *   unary       := 'not' unary | comparison
 *   comparison  := additive ( '&gt;' | '&gt;=' | '&lt;' | '&lt;=' | '==' | '!=' ) additive
 *                 | grouped
 *   grouped     := '(' expression ')'
 *   additive    := multiplicative ( ('+' | '-') multiplicative )*
 *   multiplicative := operand ( ('*' | '/') operand )*
 *   operand     := NUMBER | NAME | function | grouped
 *   function    := NAME '(' additive ( ',' additive )* ')'
 * </pre>
 *
 * <p>Arithmetic exists because some rules combine metrics, for example the SAP
 * rule's distance from the main sequence. The built-in function whitelist is
 * limited to abs, min and max. No scripting engine is involved: a rule file can
 * only compare numbers, which keeps the rule set auditable and safe to load from
 * an untrusted repository.
 */
public final class ExpressionParser {

    private final String source;
    private final List<String> tokens;
    private int position;

    private ExpressionParser(String source) {
        this.source = source;
        this.tokens = tokenize(source);
    }

    /** Parses a condition into an evaluable expression. */
    public static Expression parse(String source) {
        ExpressionParser parser = new ExpressionParser(source);
        Expression expression = parser.parseOr();
        if (parser.position < parser.tokens.size()) {
            throw new IllegalArgumentException(
                    "unexpected token '" + parser.tokens.get(parser.position) + "' in: " + source);
        }
        return expression;
    }

    private static List<String> tokenize(String source) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (Character.isDigit(c)
                    || (c == '.' && i + 1 < n && Character.isDigit(source.charAt(i + 1)))) {
                int start = i;
                while (i < n && (Character.isDigit(source.charAt(i)) || source.charAt(i) == '.')) {
                    i++;
                }
                tokens.add(source.substring(start, i));
            } else if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(source.charAt(i))
                        || source.charAt(i) == '_'
                        || source.charAt(i) == '.')) {
                    i++;
                }
                tokens.add(source.substring(start, i));
            } else if (c == '>' || c == '<' || c == '!' || c == '=') {
                if (i + 1 < n && source.charAt(i + 1) == '=') {
                    tokens.add(source.substring(i, i + 2));
                    i += 2;
                } else {
                    tokens.add(String.valueOf(c));
                    i++;
                }
            } else if (c == '(' || c == ')' || c == '+' || c == '-' || c == '*' || c == '/'
                    || c == ',') {
                tokens.add(String.valueOf(c));
                i++;
            } else {
                throw new IllegalArgumentException("illegal character '" + c + "' in: " + source);
            }
        }
        return tokens;
    }

    private Expression parseOr() {
        Expression left = parseAnd();
        while (peekIs("or")) {
            position++;
            Expression right = parseAnd();
            left = new Expression.Logical("or", left, right);
        }
        return left;
    }

    private Expression parseAnd() {
        Expression left = parseUnary();
        while (peekIs("and")) {
            position++;
            Expression right = parseUnary();
            left = new Expression.Logical("and", left, right);
        }
        return left;
    }

    private Expression parseUnary() {
        if (peekIs("not")) {
            position++;
            return new Expression.Negation(parseUnary());
        }
        return parseComparison();
    }

    private Expression parseComparison() {
        Expression left = parseAdditive();
        String operator = peekOperator();
        if (operator == null) {
            // A grouped condition, such as "(a < 1 and b < 2)", is already a
            // complete condition and needs no comparison of its own.
            if (left instanceof Expression.Comparison
                    || left instanceof Expression.Logical
                    || left instanceof Expression.Negation) {
                return left;
            }
            throw new IllegalArgumentException("expected comparison operator in: " + source);
        }
        position++;
        Expression right = parseAdditive();
        return new Expression.Comparison(left, operator, right);
    }

    private Expression parseAdditive() {
        Expression left = parseMultiplicative();
        while (position < tokens.size()
                && (tokens.get(position).equals("+") || tokens.get(position).equals("-"))) {
            String operator = tokens.get(position++);
            Expression right = parseMultiplicative();
            left = new Expression.Arithmetic(operator, left, right);
        }
        return left;
    }

    private Expression parseMultiplicative() {
        Expression left = parseOperand();
        while (position < tokens.size()
                && (tokens.get(position).equals("*") || tokens.get(position).equals("/"))) {
            String operator = tokens.get(position++);
            Expression right = parseOperand();
            left = new Expression.Arithmetic(operator, left, right);
        }
        return left;
    }

    private String peekOperator() {
        if (position >= tokens.size()) {
            return null;
        }
        String token = tokens.get(position);
        return switch (token) {
            case ">", ">=", "<", "<=", "==", "!=" -> token;
            default -> null;
        };
    }

    private Expression parseOperand() {
        if (position >= tokens.size()) {
            throw new IllegalArgumentException("unexpected end of expression: " + source);
        }
        String token = tokens.get(position++);
        if ("(".equals(token)) {
            Expression nested = parseOr();
            expect(")");
            return nested;
        }
        if ("-".equals(token)) {
            Expression operand = parseOperand();
            if (operand instanceof Expression.Operand.LiteralOperand literal) {
                return new Expression.Operand.LiteralOperand(-literal.value());
            }
            return new Expression.Arithmetic("*", new Expression.Operand.LiteralOperand(-1), operand);
        }
        if (token.matches("-?\\d+(\\.\\d+)?")) {
            return new Expression.Operand.LiteralOperand(Double.parseDouble(token));
        }
        String lower = token.toLowerCase(Locale.ROOT);
        if ("true".equals(lower)) {
            return new Expression.Operand.LiteralOperand(1.0);
        }
        if ("false".equals(lower)) {
            return new Expression.Operand.LiteralOperand(0.0);
        }
        if (isFunctionCall(token)) {
            return parseFunctionCall(token);
        }
        // Names resolve at evaluation time: metric first, then rule constant.
        return new Expression.Operand.NameOperand(token);
    }

    /** Whether the given name is followed by an opening parenthesis. */
    private boolean isFunctionCall(String token) {
        return token.matches("[A-Za-z_][A-Za-z0-9_]*")
                && position < tokens.size()
                && tokens.get(position).equals("(");
    }

    private Expression parseFunctionCall(String name) {
        position++; // consume '('
        List<Expression> args = new ArrayList<>();
        if (!peekIs(")")) {
            args.add(parseAdditive());
            while (peekIs(",")) {
                position++;
                args.add(parseAdditive());
            }
        }
        expect(")");
        return new Expression.Function(name.toLowerCase(Locale.ROOT), args);
    }

    private void expect(String token) {
        if (position >= tokens.size() || !tokens.get(position).equals(token)) {
            throw new IllegalArgumentException("expected '" + token + "' in: " + source);
        }
        position++;
    }

    private boolean peekIs(String keyword) {
        if (position >= tokens.size()) {
            return false;
        }
        return tokens.get(position).equalsIgnoreCase(keyword);
    }
}
