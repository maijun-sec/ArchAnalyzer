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

package io.archanalyzer.go;

import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.ReferenceKind;
import io.archanalyzer.core.model.StructuralNode;
import io.archanalyzer.core.model.TypeNode;
import io.archanalyzer.go.antlr.GoLexer;
import io.archanalyzer.go.antlr.GoParser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads what a Go body does with the types it can prove.
 *
 * <p>Go writes its types down: a field, a parameter, a result, a conversion,
 * a composite literal and a type assertion all carry one. This class follows
 * those written types through a body and turns them into the edges of the
 * model: the fields that are read, the members that are called and the types
 * that are named.
 *
 * <p>The class never infers what the source does not write. The type of a
 * local variable that was given a value instead of a type - {@code x := f()} -
 * is unknown, and the frontend skips it rather than guess. The same holds for
 * the result of a call: a chain that goes through a call is not followed.
 *
 * <p>The one exception is a generic instantiation: {@code x := NewStack[int]()}
 * writes its type down, because the callee names the generic type, the type
 * arguments say which one is meant and the declared result of the callee says
 * what the call builds.
 */
final class GoResolver {

    private final GoModelBuilder builder;
    private final PackageNode pkg;
    private final Map<String, GoTypeRef> packageVariables;

    /** The member that is being analysed. */
    private BehaviouralNode member;
    /** The type that declares the member, null for a free function. */
    private TypeNode owner;
    /** The scopes of the body, the outermost one first. */
    private final List<Map<String, GoTypeRef>> scopes = new ArrayList<>();
    /**
     * The names that the body of the member declares.
     *
     * <p>A local variable or a parameter hides a global variable of the
     * same name: the name stands for the local one, and the global is not
     * read at all. The frontend has to know the names the body declares to
     * leave such a global out.
     */
    private final Set<String> declaredNames = new LinkedHashSet<>();
    /** The fields of the enclosing type that the body writes to. */
    private int ownFieldWrites;
    /**
     * The types that the functions of the file return, by their name.
     *
     * <p>A generic instantiation builds what the function it calls declares it
     * builds, and the declaration is read before the call that uses it.
     */
    private final Map<String, TypeNode> returnTypes = new LinkedHashMap<>();
    /**
     * The types that the methods of the project return, by the name of the
     * type that declares them and the name of the method.
     *
     * <p>The result of a method is written in its declaration, and a chain
     * that goes through a call reaches the fields of that result.
     */
    private final Map<String, TypeNode> methodResults = new LinkedHashMap<>();

    GoResolver(GoModelBuilder builder,
               PackageNode pkg,
               Map<String, GoTypeRef> packageVariables) {
        this.builder = builder;
        this.pkg = pkg;
        this.packageVariables = packageVariables;
    }

    // ---- the entry point ----------------------------------------------------

    /**
     * Reads the signature and the body of a member.
     *
     * <p>The member already exists when the body is read: the complexity and
     * the nesting of the body were counted before it was created.
     *
     * @return the names that the body declares: the parameters, the local
     *         variables and the variables of the range clauses. A name of
     *         that list hides a global variable of the same name.
     */
    Set<String> analyse(BehaviouralNode member,
                          TypeNode owner,
                          GoParser.ReceiverContext receiver,
                          GoParser.SignatureContext signature,
                          GoParser.BlockContext body) {
        this.member = member;
        this.owner = owner;
        this.scopes.clear();
        this.scopes.add(new LinkedHashMap<>());
        this.declaredNames.clear();
        this.ownFieldWrites = 0;

        if (receiver != null) {
            GoParser.ParameterDeclContext declaration = firstParameter(receiver.parameters());
            if (declaration != null) {
                GoTypeRef type = GoTypeReader.read(declaration.type_());
                for (String name : names(declaration.identifierList())) {
                    declare(name, type);
                }
                recordTypeReference(type, lineOf(declaration));
            }
        }

        if (signature != null) {
            GoParser.ParametersContext parameters = signature.parameters();
            if (parameters != null) {
                for (GoParser.ParameterDeclContext declaration : parameters.parameterDecl()) {
                    GoTypeRef type = GoTypeReader.read(declaration.type_());
                    for (String name : names(declaration.identifierList())) {
                        declare(name, type);
                    }
                    recordTypeReference(type, lineOf(declaration));
                }
            }
            // The type a function returns is a dependency of the member on
            // it, and the model keeps it as a fact of its own.
            TypeNode resultType = recordTypeReference(
                    GoTypeReader.readResult(signature.result()), lineOf(signature.result()));
            if (resultType != null) {
                member.setReturnTypeFqn(resultType.fqn());
                returnTypes.put(member.simpleName(), resultType);
                if (owner != null) {
                    // The result of a method tells what the call of it builds.
                    methodResults.put(owner.simpleName() + "." + member.simpleName(),
                            resultType);
                }
            }
        }

        if (body != null) {
            visit(body);
        }

        if (isAccessor()) {
            member.markAccessor();
        }
        return declaredNames;
    }

    /**
     * Whether the member is a pure reader of the data of its own type.
     *
     * <p>Go has no convention of getters, so the decision is made on the body
     * and not on the name: a member that reads the fields of its own type,
     * calls nothing, writes nothing and takes no branch is a reader.
     */
    private boolean isAccessor() {
        return !member.accessesOwnData().isEmpty()
                && member.accessesForeignData().isEmpty()
                && member.calledMethods().isEmpty()
                && ownFieldWrites == 0
                && member.cyclomaticComplexity() <= 1;
    }

    // ---- the scopes ---------------------------------------------------------

    private void pushScope() {
        scopes.add(new LinkedHashMap<>());
    }

    private void popScope() {
        if (scopes.size() > 1) {
            scopes.remove(scopes.size() - 1);
        }
    }

    private void declare(String name, GoTypeRef type) {
        if (name == null || name.isBlank() || "_".equals(name)) {
            return;
        }
        scopes.get(scopes.size() - 1).put(name, type);
        declaredNames.add(name);
    }

    /** The type of a name that is visible where the body is being read. */
    private GoTypeRef lookup(String name) {
        for (int i = scopes.size() - 1; i >= 0; i--) {
            GoTypeRef type = scopes.get(i).get(name);
            if (type != null) {
                return type;
            }
        }
        return packageVariables.get(name);
    }

    // ---- the walk -----------------------------------------------------------

    private void visit(ParseTree node) {
        if (node == null) {
            return;
        }
        if (node instanceof GoParser.BlockContext block) {
            pushScope();
            children(block);
            popScope();
            return;
        }
        if (node instanceof GoParser.IfStmtContext ifStatement) {
            pushScope();
            children(ifStatement);
            popScope();
            return;
        }
        if (node instanceof GoParser.ForStmtContext forStatement) {
            pushScope();
            children(forStatement);
            popScope();
            return;
        }
        if (node instanceof GoParser.SwitchStmtContext switchStatement) {
            pushScope();
            children(switchStatement);
            popScope();
            return;
        }
        if (node instanceof GoParser.SelectStmtContext selectStatement) {
            pushScope();
            children(selectStatement);
            popScope();
            return;
        }
        if (node instanceof GoParser.TypeSwitchStmtContext typeSwitch) {
            visitTypeSwitch(typeSwitch);
            return;
        }
        if (node instanceof GoParser.ExprSwitchStmtContext expressionSwitch) {
            pushScope();
            children(expressionSwitch);
            popScope();
            return;
        }
        if (node instanceof GoParser.PrimaryExprContext primary) {
            visitPrimary(primary);
            return;
        }
        if (node instanceof GoParser.OperandContext operand) {
            visitOperand(operand);
            return;
        }
        if (node instanceof GoParser.SimpleStmtContext simple) {
            visitSimpleStatement(simple);
            return;
        }
        if (node instanceof GoParser.DeclarationContext declaration) {
            visitDeclaration(declaration);
            return;
        }
        if (node instanceof GoParser.RangeClauseContext range) {
            visitRange(range);
            return;
        }
        children(node);
    }

    private void children(ParseTree node) {
        for (int i = 0; i < node.getChildCount(); i++) {
            visit(node.getChild(i));
        }
    }

    /** Reads a type switch, where the guard takes the type of the case. */
    private void visitTypeSwitch(GoParser.TypeSwitchStmtContext typeSwitch) {
        GoParser.TypeSwitchGuardContext guard = typeSwitch.typeSwitchGuard();
        String name = guard == null ? null : text(guard.IDENTIFIER());
        pushScope();
        if (guard != null) {
            visit(guard.primaryExpr());
        }
        for (GoParser.TypeCaseClauseContext clause : typeSwitch.typeCaseClause()) {
            GoTypeRef caseType = null;
            GoParser.TypeSwitchCaseContext typeCase = clause.typeSwitchCase();
            if (typeCase != null && typeCase.typeList() != null
                    && !typeCase.typeList().type_().isEmpty()) {
                caseType = GoTypeReader.read(typeCase.typeList().type_().get(0));
            }
            if (name != null && caseType != null) {
                declare(name, caseType);
            }
            visit(clause);
        }
        popScope();
    }

    /** Reads a statement that is not an expression: a declaration or an assignment. */
    private void visitSimpleStatement(GoParser.SimpleStmtContext simple) {
        GoParser.ShortVarDeclContext declaration = simple.shortVarDecl();
        if (declaration != null) {
            GoTypeRef type = null;
            GoParser.ExpressionListContext values = declaration.expressionList();
            if (values != null && values.expression().size() == 1) {
                type = explicitTypeOf(values.expression().get(0));
            }
            for (String name : names(declaration.identifierList())) {
                declare(name, type);
            }
            if (values != null) {
                for (GoParser.ExpressionContext expression : values.expression()) {
                    visit(expression);
                }
            }
            return;
        }
        GoParser.AssignmentContext assignment = simple.assignment();
        if (assignment != null) {
            visitAssignment(assignment);
            return;
        }
        children(simple);
    }

    /** Reads an assignment, and notes the fields it writes to. */
    private void visitAssignment(GoParser.AssignmentContext assignment) {
        List<GoParser.ExpressionListContext> sides = assignment.expressionList();
        boolean compound = assignment.assign_op() != null && assignment.assign_op().ASSIGN() == null;
        if (!compound && !sides.isEmpty()) {
            for (GoParser.ExpressionContext expression : sides.get(0).expression()) {
                markWrite(expression);
            }
        }
        for (GoParser.ExpressionListContext side : sides) {
            for (GoParser.ExpressionContext expression : side.expression()) {
                visit(expression);
            }
        }
    }

    /** Notes that an expression writes to a field of the enclosing type. */
    private void markWrite(GoParser.ExpressionContext expression) {
        String name = writtenFieldName(expression);
        if (name == null) {
            return;
        }
        GoParser.PrimaryExprContext primary = expression.primaryExpr();
        GoTypeRef receiver = typeOf(primary.primaryExpr());
        TypeNode target = resolve(receiver);
        if (target == null || owner == null || target != owner) {
            return;
        }
        if (fieldOf(target, name) != null) {
            ownFieldWrites++;
        }
    }

    /**
     * The name of the field that an expression writes to, or null when the
     * expression writes to something else.
     *
     * <p>A write reaches a field either directly - {@code o.total = 1} - or
     * through an element of it - {@code o.items[0] = item}.
     */
    private String writtenFieldName(GoParser.ExpressionContext expression) {
        GoParser.PrimaryExprContext primary = expression.primaryExpr();
        if (primary == null) {
            return null;
        }
        if (primary.IDENTIFIER() != null && primary.primaryExpr() != null) {
            return primary.IDENTIFIER().getText();
        }
        GoParser.PrimaryExprContext base = primary.primaryExpr();
        if (base != null && base.IDENTIFIER() != null && base.primaryExpr() != null) {
            return base.IDENTIFIER().getText();
        }
        return null;
    }

    /** Reads a declaration of the body: a variable, a constant or a type. */
    private void visitDeclaration(GoParser.DeclarationContext declaration) {
        GoParser.VarDeclContext variables = declaration.varDecl();
        if (variables != null) {
            for (GoParser.VarSpecContext spec : variables.varSpec()) {
                GoTypeRef type = GoTypeReader.read(spec.type_());
                if (type == null && spec.expressionList() != null
                        && spec.expressionList().expression().size() == 1) {
                    type = explicitTypeOf(spec.expressionList().expression().get(0));
                }
                for (String name : names(spec.identifierList())) {
                    declare(name, type);
                }
                if (spec.expressionList() != null) {
                    for (GoParser.ExpressionContext expression : spec.expressionList().expression()) {
                        visit(expression);
                    }
                }
            }
            return;
        }
        GoParser.ConstDeclContext constants = declaration.constDecl();
        if (constants != null) {
            for (GoParser.ConstSpecContext spec : constants.constSpec()) {
                GoTypeRef type = GoTypeReader.read(spec.type_());
                for (String name : names(spec.identifierList())) {
                    declare(name, type);
                }
                if (spec.expressionList() != null) {
                    for (GoParser.ExpressionContext expression : spec.expressionList().expression()) {
                        visit(expression);
                    }
                }
            }
            return;
        }
        children(declaration);
    }

    /**
     * Reads a range clause, where the variables take the type of the elements
     * that are ranged over.
     */
    private void visitRange(GoParser.RangeClauseContext range) {
        GoTypeRef source = range.expression() == null ? null : typeOf(range.expression());
        GoTypeRef element = source == null ? null : source.elementOrValue();
        GoTypeRef key = source == null ? null : source.key();
        List<String> declared = names(range.identifierList());
        for (int i = 0; i < declared.size(); i++) {
            GoTypeRef type = null;
            if (i == 0 && source != null && source.kind() == GoTypeRef.Kind.MAP) {
                type = key;
            } else {
                type = element;
            }
            declare(declared.get(i), type);
        }
        if (range.expression() != null) {
            visit(range.expression());
        }
    }

    // ---- the expressions ----------------------------------------------------

    /** Reads a primary expression, the heart of every Go expression. */
    private void visitPrimary(GoParser.PrimaryExprContext primary) {
        GoParser.PrimaryExprContext base = primary.primaryExpr();
        GoParser.ArgumentsContext arguments = primary.arguments();
        GoParser.IndexContext index = primary.index();
        GoParser.Slice_Context slice = primary.slice_();
        GoParser.TypeAssertionContext assertion = primary.typeAssertion();

        if (base != null) {
            visit(base);
        }

        if (assertion != null) {
            recordTypeReference(GoTypeReader.read(assertion.type_()), lineOf(assertion));
            return;
        }

        if (arguments != null) {
            visitCall(primary, base, arguments);
            return;
        }

        if (index != null) {
            children(index);
            return;
        }

        if (slice != null) {
            children(slice);
            return;
        }

        if (base != null && primary.IDENTIFIER() != null) {
            recordFieldAccess(base, primary.IDENTIFIER().getText(),
                    primary.IDENTIFIER().getSymbol().getLine(), isCalleeOf(primary));
        }
    }

    /** Reads a call: a call of a method, of a function or a conversion. */
    private void visitCall(GoParser.PrimaryExprContext primary,
                           GoParser.PrimaryExprContext base,
                           GoParser.ArgumentsContext arguments) {
        int arity = arguments.expressionList() == null
                ? 0 : arguments.expressionList().expression().size();
        String name = base == null ? null : selectorName(base);

        if (name == null) {
            String callee = base == null ? null : plainName(base);
            if (callee != null) {
                recordPlainCall(callee, arity, arguments);
            }
        } else {
            TypeNode receiver = resolve(receiverTypeOf(base));
            if (receiver != null) {
                recordMethodCall(receiver, name, arity, lineOf(primary));
            } else {
                recordPackageCall(base, name, arity);
            }
            recordCallChain(primary, base, name);
        }

        if (arguments.type_() != null) {
            recordTypeReference(GoTypeReader.read(arguments.type_()), lineOf(arguments));
        }
        if (arguments.expressionList() != null) {
            for (GoParser.ExpressionContext expression : arguments.expressionList().expression()) {
                visit(expression);
            }
        }
    }

    /**
     * Records the chain of calls that ends at the given call.
     *
     * <p>A chain is a call that is made on the result of another call, as in
     * {@code a.b().c()}. It spreads one request over several objects, which
     * is what the core counts as a message chain. A chain whose calls cannot
     * all be resolved is left out.
     */
    private void recordCallChain(GoParser.PrimaryExprContext call,
                                 GoParser.PrimaryExprContext base,
                                 String name) {
        if (isPartOfLongerChain(call)) {
            return;
        }
        List<String> chain = new ArrayList<>();
        GoParser.PrimaryExprContext current = call;
        while (current != null && current.arguments() != null) {
            GoParser.PrimaryExprContext callee = current.primaryExpr();
            String called = callee == null ? null : selectorName(callee);
            if (called == null) {
                return;
            }
            String qualified = qualifiedNameOf(callee, called);
            if (qualified == null) {
                return;
            }
            chain.add(0, qualified);
            GoParser.PrimaryExprContext receiver = callee.primaryExpr();
            current = receiver != null && receiver.arguments() != null ? receiver : null;
        }
        if (chain.size() > 1) {
            member.addCallChain(chain);
        }
    }

    /** Whether the given call is only part of a chain that starts further out. */
    private boolean isPartOfLongerChain(GoParser.PrimaryExprContext call) {
        org.antlr.v4.runtime.tree.ParseTree parent = call.getParent();
        if (!(parent instanceof GoParser.PrimaryExprContext outer)) {
            return false;
        }
        return outer.primaryExpr() == call;
    }

    /** The qualified name of the member a call names, or null. */
    private String qualifiedNameOf(GoParser.PrimaryExprContext base, String name) {
        GoParser.PrimaryExprContext receiver = base.primaryExpr();
        if (receiver == null) {
            return null;
        }
        TypeNode declaring = resolve(receiverTypeOf(base));
        if (declaring != null) {
            BehaviouralNode found = builder.findMethod(declaring, name);
            return found == null ? null : found.fqn();
        }
        String qualifier = plainName(receiver);
        if (qualifier == null) {
            return null;
        }
        PackageNode owning = builder.packageByName(qualifier);
        if (owning == null) {
            return null;
        }
        BehaviouralNode found = builder.findPackageFunction(owning, name);
        return found == null ? null : found.fqn();
    }

    /** Reads a call whose name is written on its own. */
    private void recordPlainCall(String callee, int arity, GoParser.ArgumentsContext arguments) {
        if ("new".equals(callee)) {
            // new(T) names a type, and the grammar reads it as a call whose
            // first argument is a type. The caller reads that type
            // argument, so that it is recorded once and only once.
            return;
        }
        GoTypeRef conversion = namedRef(callee);
        if (conversion != null && resolve(conversion) != null) {
            // A conversion: Order(o) is the way a value is turned into an
            // Order, and it names the type.
            recordTypeReference(conversion, lineOf(arguments));
            return;
        }
        BehaviouralNode target = builder.findPackageFunction(pkg, callee, arity);
        if (target != null) {
            builder.model().countReference(ReferenceKind.CALL, true);
            builder.recordCall(member, target, null);
            return;
        }
        // The name may be a function of the standard library, as "len" is,
        // or one of another package of the project. The frontend cannot
        // tell, and it did not look for the name in a type of the project:
        // the call is not counted.
        builder.recordUnresolvedCall(member, pkg.fqn() + "." + callee + "(" + arity + ")", null);
    }

    /**
     * Reads a call on a value: a method of the type of the value.
     *
     * <p>The value is a type of the project, so the frontend looks for the
     * method in it. The name either binds to a member of the model or it
     * does not.
     */
    private void recordMethodCall(TypeNode receiver, String name, int arity, int line) {
        BehaviouralNode target = builder.findMethod(receiver, name, arity);
        if (target != null) {
            builder.model().countReference(ReferenceKind.CALL, true);
            // The type that declares the method is the one the call reaches.
            // It is the receiver itself, unless the method is promoted from a
            // type that the receiver embeds.
            TypeNode declaring = target.owner() == null ? receiver : target.owner();
            builder.recordCall(member, target, declaring);
            return;
        }
        // The value is a type of the project, so the method belongs to the
        // project and the model does not hold it. The sample says where the
        // name stands.
        builder.model().countUnresolved(ReferenceKind.CALL,
                member.sourceFile(),
                line,
                receiver.fqn() + "." + name + "(" + arity + ")",
                "the method is not bound in the analyzed model");
        builder.recordUnresolvedCall(member,
                receiver.fqn() + "." + name + "(" + arity + ")", receiver);
    }

    /**
     * Reads a call on a package: pkg.F(...).
     *
     * <p>A package that the model does not hold belongs to the standard
     * library or to another project, and the frontend did not look for the
     * function in the model of the project. A package that the model holds
     * is looked for, and the name either binds to a function of it or it
     * does not.
     */
    private void recordPackageCall(GoParser.PrimaryExprContext base, String name, int arity) {
        String qualifier = base == null ? null : plainName(base.primaryExpr());
        if (qualifier == null) {
            return;
        }
        PackageNode target = builder.packageByName(qualifier);
        if (target == null) {
            // A package of another project or of the standard library: the
            // model does not hold it, and nothing is drawn.
            return;
        }
        BehaviouralNode function = builder.findPackageFunction(target, name, arity);
        if (function != null) {
            builder.model().countReference(ReferenceKind.CALL, true);
            builder.recordCall(member, function, null);
            return;
        }
        // The package is one of the project, so the function belongs to the
        // project and the model does not hold it. The sample says where the
        // name stands.
        builder.model().countUnresolved(ReferenceKind.CALL,
                member.sourceFile(),
                lineOf(base),
                target.fqn() + "." + name + "(" + arity + ")",
                "the function is not bound in the analyzed model");
    }

    /** Reads an operand: a literal, a name or a method expression. */
    private void visitOperand(GoParser.OperandContext operand) {
        GoParser.LiteralContext literal = operand.literal();
        if (literal != null) {
            GoParser.CompositeLitContext composite = literal.compositeLit();
            if (composite != null) {
                recordTypeReference(GoTypeReader.readLiteralType(composite.literalType()),
                        lineOf(composite));
                if (composite.literalValue() != null) {
                    children(composite.literalValue());
                }
                return;
            }
            GoParser.FunctionLitContext function = literal.functionLit();
            if (function != null) {
                pushScope();
                children(function);
                popScope();
            }
            return;
        }
        children(operand);
    }

    /**
     * Records that the body reads a field of a type it can name.
     *
     * <p>The frontend looks for the attribute in the type of the value. A
     * value whose type is not one of the project is not looked for at all:
     * the attribute belongs to the standard library or to a third party, and
     * the model of the project does not miss it. A value whose type is one
     * of the project is looked for, and the name either binds to an
     * attribute of the model or it does not.
     *
     * <p>A selector that a call is made on names a member and not an
     * attribute. The frontend looks for the member in the type of the value,
     * and it does not look for an attribute of the same name: counting one
     * would say that an attribute is missing where a member is meant.
     */
    private void recordFieldAccess(GoParser.PrimaryExprContext base,
                                   String name,
                                   int line,
                                   boolean callee) {
        TypeNode target = resolve(typeOf(base));
        if (target == null) {
            // The type of the value is not one of the project, so the
            // frontend did not look for the attribute in the model of the
            // project.
            return;
        }
        StructuralNode field = fieldOf(target, name);
        if (field == null) {
            if (callee) {
                // The name is the one of a member that a call is made on,
                // and the member is looked for by the call itself.
                return;
            }
            // The value is a type of the project, so the attribute belongs
            // to the project and the model does not hold it. The sample
            // says where the name stands.
            builder.model().countUnresolved(ReferenceKind.FIELD,
                    member.sourceFile(),
                    line,
                    name,
                    "the attribute is not bound in the analyzed model");
            return;
        }
        if (!callee) {
            builder.model().countReference(ReferenceKind.FIELD, true);
        }
        builder.recordAccess(member, field, owner);
    }

    /**
     * Whether the selector is the name of the member that a call is made on.
     *
     * <p>A selector that a call is made on names a member and not an
     * attribute, so the attribute of the same name is not looked for.
     */
    private static boolean isCalleeOf(GoParser.PrimaryExprContext selector) {
        ParseTree parent = selector.getParent();
        if (!(parent instanceof GoParser.PrimaryExprContext outer)) {
            return false;
        }
        return outer.arguments() != null && outer.primaryExpr() == selector;
    }

    /**
     * The field a type carries under a name.
     *
     * <p>A structure that embeds another one promotes the fields of the
     * embedded structure, so a read of a promoted field is a read of a field
     * of the embedded type. The promotion goes as deep as the embedding
     * goes, just like the promotion of the methods does.
     */
    private StructuralNode fieldOf(TypeNode type, String name) {
        return fieldOf(type, name, new LinkedHashSet<>());
    }

    /** The field a type carries under a name, the types seen on the way. */
    private StructuralNode fieldOf(TypeNode type, String name, Set<TypeNode> seen) {
        StructuralNode field = builder.fieldOf(type, name);
        if (field != null) {
            return field;
        }
        if (!seen.add(type)) {
            return null;
        }
        for (StructuralNode embedded : type.fields()) {
            TypeNode target = resolve(builder.fieldType(embedded));
            if (target == null || target == type) {
                continue;
            }
            field = fieldOf(target, name, seen);
            if (field != null) {
                return field;
            }
        }
        return null;
    }

    // ---- the types ----------------------------------------------------------

    /**
     * The type of an expression, when it can be known.
     *
     * <p>A call does not write its type down, but the declaration of the
     * callee does: a method that returns a type of the project says what
     * the call builds, and so does a function of the package. A chain that
     * goes through a call therefore reaches the fields of that result.
     */
    private GoTypeRef typeOf(ParseTree node) {
        if (node instanceof GoParser.PrimaryExprContext primary) {
            if (primary.typeAssertion() != null) {
                return GoTypeReader.read(primary.typeAssertion().type_());
            }
            if (primary.arguments() != null) {
                return callResultType(primary);
            }
            if (primary.index() != null) {
                GoTypeRef receiver = typeOf(primary.primaryExpr());
                return receiver == null ? null : receiver.elementOrValue();
            }
            if (primary.slice_() != null) {
                return null;
            }
            if (primary.IDENTIFIER() != null && primary.primaryExpr() != null) {
                TypeNode target = resolve(typeOf(primary.primaryExpr()));
                StructuralNode field = target == null
                        ? null : fieldOf(target, primary.IDENTIFIER().getText());
                return field == null ? null : builder.fieldType(field);
            }
            return primary.operand() == null ? null : operandType(primary.operand());
        }
        if (node instanceof GoParser.OperandContext operand) {
            return operandType(operand);
        }
        return null;
    }

    /**
     * The type a call builds, when the callee says what it returns.
     *
     * <p>A method call is typed by the type of its receiver, a call of a
     * function of the package by the name of the function. The result is
     * the type the declaration of the callee writes down, so the chain
     * {@code a.M().Field} reaches the field of the type that {@code M}
     * returns.
     */
    private GoTypeRef callResultType(GoParser.PrimaryExprContext primary) {
        GoParser.PrimaryExprContext selector = primary.primaryExpr();
        if (selector == null) {
            return null;
        }
        if (selector.IDENTIFIER() != null) {
            // A method call: the receiver tells the type that declares it.
            TypeNode receiver = resolve(typeOf(selector.primaryExpr()));
            if (receiver == null) {
                return null;
            }
            return namedOf(methodResultOf(receiver, selector.IDENTIFIER().getText()));
        }
        if (selector.operand() != null) {
            // A call of a function of the package.
            GoParser.OperandNameContext name = selector.operand().operandName();
            if (name == null || name.qualifiedIdent() != null) {
                return null;
            }
            return namedOf(returnTypes.get(text(name.IDENTIFIER())));
        }
        return null;
    }

    /**
     * The type a method of a type returns, the promoted methods included.
     *
     * <p>A structure that embeds another one promotes its methods, so a call
     * of a promoted method answers with the result of the method that is
     * declared in the embedded type.
     */
    private TypeNode methodResultOf(TypeNode type, String name) {
        return methodResultOf(type, name, new LinkedHashSet<>());
    }

    /** The result of a method of a type, the types seen on the way. */
    private TypeNode methodResultOf(TypeNode type, String name, Set<TypeNode> seen) {
        if (type == null) {
            return null;
        }
        TypeNode result = methodResults.get(type.simpleName() + "." + name);
        if (result != null) {
            return result;
        }
        if (!seen.add(type)) {
            return null;
        }
        for (StructuralNode embedded : type.fields()) {
            TypeNode target = resolve(builder.fieldType(embedded));
            if (target == null || target == type) {
                continue;
            }
            result = methodResultOf(target, name, seen);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /** A reference to a type of the model, by the name it is known under. */
    private GoTypeRef namedOf(TypeNode type) {
        if (type == null || type.owningPackage() == null) {
            return null;
        }
        return GoTypeRef.named(type.simpleName(),
                type.owningPackage().simpleName(),
                type.simpleName());
    }

    /** The type of an operand: a name or a composite literal. */
    private GoTypeRef operandType(GoParser.OperandContext operand) {
        GoParser.OperandNameContext name = operand.operandName();
        if (name != null) {
            if (name.qualifiedIdent() != null) {
                return null;
            }
            String text = text(name.IDENTIFIER());
            return text == null ? null : lookup(text);
        }
        GoParser.LiteralContext literal = operand.literal();
        if (literal != null && literal.compositeLit() != null) {
            return GoTypeReader.readLiteralType(literal.compositeLit().literalType());
        }
        return null;
    }

    /**
     * The type of an expression, when the expression writes the type down.
     *
     * <p>A composite literal, a conversion and a type assertion all name
     * their type, and so do the three shapes that build a value of a named
     * type: the address of a literal, {@code &T{}}, and the two builtins
     * that take a type, {@code new(T)} and {@code make([]T, n)}. Anything
     * else - a call above all - does not.
     */
    private GoTypeRef explicitTypeOf(ParseTree node) {
        if (node instanceof GoParser.ExpressionContext expression) {
            if (expression.primaryExpr() != null) {
                return explicitTypeOf(expression.primaryExpr());
            }
            // The expression carries no primary expression of its own: it is
            // built on an operator. The address of a literal is the only
            // one that writes a type down.
            return addressOf(expression);
        }
        if (node instanceof GoParser.PrimaryExprContext primary) {
            if (primary.typeAssertion() != null) {
                return GoTypeReader.read(primary.typeAssertion().type_());
            }
            if (primary.arguments() != null) {
                // A call: the ones that write a type down are the builtins
                // new(T) and make([]T, n) and a generic instantiation.
                GoTypeRef builtin = builtinTypeOf(primary);
                if (builtin != null) {
                    return builtin;
                }
                GoTypeRef instantiation = instantiatedTypeOf(primary);
                return instantiation != null ? instantiation : callResultType(primary);
            }
            if (primary.primaryExpr() != null) {
                return null;
            }
            return primary.operand() == null ? null : explicitTypeOf(primary.operand());
        }
        if (node instanceof GoParser.OperandContext operand) {
            GoParser.LiteralContext literal = operand.literal();
            if (literal != null && literal.compositeLit() != null) {
                return GoTypeReader.readLiteralType(literal.compositeLit().literalType());
            }
            GoParser.OperandNameContext name = operand.operandName();
            if (name != null && name.qualifiedIdent() == null) {
                GoTypeRef reference = namedRef(text(name.IDENTIFIER()));
                if (reference != null && resolve(reference) != null) {
                    return reference;
                }
            }
            return null;
        }
        return null;
    }

    /**
     * The type of the address of an expression: {@code &T{}} is a pointer to
     * the type of the literal.
     *
     * <p>The address of a composite literal is the idiomatic way of getting a
     * value of a type in Go, and a local variable that is given one has a
     * type. A dereference or a sign tells no type at all.
     */
    private GoTypeRef addressOf(GoParser.ExpressionContext expression) {
        if (expression == null || expression.unary_op == null
                || expression.unary_op.getType() != GoLexer.AMPERSAND) {
            // Only the address of a value writes a type down. A sign, a
            // dereference or a binary operator tells none.
            return null;
        }
        List<GoParser.ExpressionContext> parts = expression.expression();
        if (parts.isEmpty()) {
            return null;
        }
        GoTypeRef inner = explicitTypeOf(parts.get(0));
        if (inner == null) {
            return null;
        }
        return GoTypeRef.composite(GoTypeRef.Kind.POINTER, "*" + inner.text(),
                inner, null, null, null);
    }

    /**
     * The type that a builtin of the language builds.
     *
     * <p>The grammar reads the builtins that take a type - new(T) and
     * make([]T, n) - as calls whose first argument is a type. new(T) builds
     * a pointer to the type, and make([]T, n) builds a value of the type.
     */
    private GoTypeRef builtinTypeOf(GoParser.PrimaryExprContext primary) {
        String callee = plainName(primary.primaryExpr());
        if (!"new".equals(callee) && !"make".equals(callee)) {
            return null;
        }
        GoTypeRef named = typeArgumentOf(primary.arguments());
        if (named == null) {
            return null;
        }
        if ("make".equals(callee)) {
            return named;
        }
        return GoTypeRef.composite(GoTypeRef.Kind.POINTER, "*" + named.text(),
                named, null, null, null);
    }

    /**
     * The type that a generic instantiation builds.
     *
     * <p>An instantiation writes its type down: the callee names the generic
     * type, the type arguments say which one is meant, and the declared
     * result of the callee says what the call builds. A call that is not an
     * instantiation tells nothing, and the frontend skips it.
     */
    private GoTypeRef instantiatedTypeOf(GoParser.PrimaryExprContext primary) {
        GoParser.PrimaryExprContext base = primary.primaryExpr();
        if (base == null) {
            return null;
        }
        GoParser.OperandContext operand = base.operand();
        if (operand == null || operand.typeArgs() == null) {
            // Only an instantiation carries type arguments.
            return null;
        }
        GoParser.OperandNameContext name = operand.operandName();
        if (name == null || name.qualifiedIdent() != null) {
            return null;
        }
        TypeNode returned = returnTypes.get(text(name.IDENTIFIER()));
        if (returned == null || returned.owningPackage() == null) {
            return null;
        }
        return GoTypeRef.named(returned.simpleName(),
                returned.owningPackage().simpleName(),
                returned.simpleName());
    }

    /**
     * The type that the argument of a builtin call names.
     *
     * <p>The grammar reads the builtins that take a type as calls whose
     * first argument is a type, and every other call as a call whose
     * arguments are expressions. A type argument is never a part of the
     * name of the type it names: a generic type is one type of the model.
     */
    private GoTypeRef typeArgumentOf(GoParser.ArgumentsContext arguments) {
        if (arguments == null) {
            return null;
        }
        if (arguments.type_() != null) {
            return GoTypeReader.read(arguments.type_());
        }
        if (arguments.expressionList() != null
                && arguments.expressionList().expression().size() == 1) {
            return namedTypeOf(arguments.expressionList().expression().get(0));
        }
        return null;
    }

    /**
     * The type that an expression names, when it names one.
     *
     * <p>An operand is a name, and a name is a type when the project holds
     * it. A qualified name names a type of another package.
     */
    private GoTypeRef namedTypeOf(ParseTree node) {
        GoParser.OperandContext operand = null;
        if (node instanceof GoParser.ExpressionContext expression) {
            operand = expression.primaryExpr() == null ? null : expression.primaryExpr().operand();
        } else if (node instanceof GoParser.OperandContext operandContext) {
            operand = operandContext;
        }
        if (operand == null) {
            return null;
        }
        // The name of an operand is the name of a type, and the type
        // arguments it is written with never become part of that name:
        // NewStack[int] names the type NewStack.
        return GoTypeReader.readOperand(operand);
    }

    /** The type of the receiver of a call, that is, of the value it is made on. */
    private GoTypeRef receiverTypeOf(GoParser.PrimaryExprContext base) {
        if (base == null) {
            return null;
        }
        return typeOf(base.primaryExpr());
    }

    /** A reference to a type by its name, or null when the name is not one. */
    private GoTypeRef namedRef(String name) {
        if (name == null || name.isBlank() || GoTypeReader.isPredeclared(name)) {
            return null;
        }
        return GoTypeRef.named(name, null, name);
    }

    // ---- the references -----------------------------------------------------

    /**
     * Records that the member names a type.
     *
     * @param type the type as the source writes it, null when it writes none
     * @param line the line the type is written on, 0 when it is not known
     * @return the type of the project the written type stands for
     */
    private TypeNode recordTypeReference(GoTypeRef type, int line) {
        if (type == null || !type.mentionsNamedType()) {
            return null;
        }
        String name = type.mentionedName();
        if (GoTypeReader.isPredeclared(name)) {
            // A type of the language itself belongs to no package.
            return null;
        }
        if (builder.isTypeParameter(pkg, name)) {
            // A type parameter is a name the source itself declares: it
            // belongs to no package, and a reference to it is never a gap
            // of the model.
            return null;
        }
        TypeNode target = resolve(type);
        if (target == null) {
            // A type of a package that is not part of the project belongs to
            // the standard library or to a third party. The model of the
            // project does not miss it, so it is not counted at all. Only a
            // type that a package of the project should hold and does not is
            // a gap of the model.
            if (builder.isProjectQualifier(type.qualifier())) {
                builder.model().countUnresolved(ReferenceKind.TYPE,
                        member.sourceFile(),
                        line,
                        name,
                        "the type is not one of the types of the project");
            }
            return null;
        }
        builder.model().countReference(ReferenceKind.TYPE, true);
        member.addReferencedType(target.fqn());
        builder.recordReference(member, target);
        return target;
    }

    /** The type a written type stands for, or null when it names none. */
    TypeNode resolve(GoTypeRef type) {
        if (type == null || !type.mentionsNamedType()) {
            return null;
        }
        String name = type.mentionedName();
        if (builder.isTypeParameter(pkg, name)) {
            // A type parameter is a name the source declares: it is not a
            // type of the model, and it is never a gap of it either.
            return null;
        }
        String qualifier = type.qualifier();
        List<TypeNode> found = new ArrayList<>();
        for (TypeNode candidate : builder.typesBySimpleName(name)) {
            if (qualifier != null) {
                if (candidate.owningPackage() != null
                        && qualifier.equals(candidate.owningPackage().simpleName())) {
                    found.add(candidate);
                }
            } else if (candidate.owningPackage() == pkg) {
                found.add(candidate);
            }
        }
        if (found.size() == 1) {
            return found.get(0);
        }
        if (found.size() > 1) {
            return null;
        }
        GoTypeRef alias = builder.aliasOf(pkg, name);
        return alias == null ? null : resolve(alias);
    }

    /** The name of a member that is written on its own, without a qualifier. */
    private String plainName(GoParser.PrimaryExprContext base) {
        if (base == null || base.IDENTIFIER() != null || base.primaryExpr() != null) {
            return null;
        }
        GoParser.OperandContext operand = base.operand();
        if (operand == null) {
            return null;
        }
        GoParser.OperandNameContext name = operand.operandName();
        if (name == null || name.qualifiedIdent() != null) {
            return null;
        }
        return text(name.IDENTIFIER());
    }

    /** The name a selector writes after its dot, or null when there is none. */
    private String selectorName(GoParser.PrimaryExprContext base) {
        if (base == null) {
            return null;
        }
        return text(base.IDENTIFIER());
    }

    // ---- the helpers --------------------------------------------------------

    private static GoParser.ParameterDeclContext firstParameter(GoParser.ParametersContext parameters) {
        if (parameters == null || parameters.parameterDecl().isEmpty()) {
            return null;
        }
        return parameters.parameterDecl().get(0);
    }

    private static List<String> names(GoParser.IdentifierListContext list) {
        List<String> out = new ArrayList<>();
        if (list == null) {
            return out;
        }
        for (TerminalNode node : list.IDENTIFIER()) {
            out.add(node.getText());
        }
        return out;
    }

    private static String text(TerminalNode node) {
        return node == null ? null : node.getText();
    }

    /** The line a rule of the tree stands on, 0 when it is not known. */
    private static int lineOf(ParseTree node) {
        if (node instanceof ParserRuleContext context && context.getStart() != null) {
            return context.getStart().getLine();
        }
        return 0;
    }

    /**
     * The types of the parameters of a signature, in the order of the
     * signature.
     *
     * <p>A type the project knows is named by its qualified name, and a type
     * the project does not know is named the way the source writes it.
     */
    List<String> parameterTypes(GoParser.SignatureContext signature) {
        List<String> out = new ArrayList<>();
        if (signature == null || signature.parameters() == null) {
            return out;
        }
        for (GoParser.ParameterDeclContext declaration : signature.parameters().parameterDecl()) {
            GoTypeRef type = GoTypeReader.read(declaration.type_());
            int count = declaration.identifierList() == null
                    ? 1 : declaration.identifierList().IDENTIFIER().size();
            for (int i = 0; i < count; i++) {
                out.add(parameterTypeName(type));
            }
        }
        return out;
    }

    /** The types of the parameters of a list of parameters. */
    List<String> parameterTypes(GoParser.ParametersContext parameters) {
        List<String> out = new ArrayList<>();
        if (parameters == null) {
            return out;
        }
        for (GoParser.ParameterDeclContext declaration : parameters.parameterDecl()) {
            GoTypeRef type = GoTypeReader.read(declaration.type_());
            int count = declaration.identifierList() == null
                    ? 1 : declaration.identifierList().IDENTIFIER().size();
            for (int i = 0; i < count; i++) {
                out.add(parameterTypeName(type));
            }
        }
        return out;
    }

    /** Remembers the type of a variable of the package. */
    void rememberVariable(String name, GoTypeRef type) {
        if (name != null && !name.isBlank()) {
            packageVariables.put(name, type);
        }
    }

    /** The name a parameter type is known under, or the type as it is written. */
    private String parameterTypeName(GoTypeRef type) {
        if (type == null) {
            return "";
        }
        TypeNode resolved = resolve(type);
        return resolved != null ? resolved.fqn() : type.text();
    }
}
