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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.jetbrains.kotlin.com.intellij.psi.PsiElement;
import org.jetbrains.kotlin.descriptors.ClassDescriptor;
import org.jetbrains.kotlin.descriptors.ConstructorDescriptor;
import org.jetbrains.kotlin.descriptors.ClassifierDescriptor;
import org.jetbrains.kotlin.descriptors.DeclarationDescriptor;
import org.jetbrains.kotlin.descriptors.FunctionDescriptor;
import org.jetbrains.kotlin.descriptors.PackageFragmentDescriptor;
import org.jetbrains.kotlin.descriptors.VariableDescriptor;
import org.jetbrains.kotlin.psi.KtBinaryExpression;
import org.jetbrains.kotlin.psi.KtCallExpression;
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression;
import org.jetbrains.kotlin.psi.KtExpression;
import org.jetbrains.kotlin.psi.KtFile;
import org.jetbrains.kotlin.psi.KtFunction;
import org.jetbrains.kotlin.psi.KtLambdaExpression;
import org.jetbrains.kotlin.psi.KtNameReferenceExpression;
import org.jetbrains.kotlin.psi.KtNullableType;
import org.jetbrains.kotlin.psi.KtParameter;
import org.jetbrains.kotlin.psi.KtReferenceExpression;
import org.jetbrains.kotlin.psi.KtTypeElement;
import org.jetbrains.kotlin.psi.KtTypeProjection;
import org.jetbrains.kotlin.psi.KtTypeReference;
import org.jetbrains.kotlin.psi.KtUserType;
import org.jetbrains.kotlin.resolve.BindingContext;
import org.jetbrains.kotlin.resolve.descriptorUtil.DescriptorUtilsKt;
import org.jetbrains.kotlin.types.KotlinType;
import org.jetbrains.kotlin.types.expressions.KotlinTypeInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the types that the sources of a Kotlin project name.
 *
 * <p>Kotlin writes its types down: a property, a parameter and the result of
 * a function all carry the type they have. The compiler knows more than the
 * source writes - it knows the type of an expression that was never
 * annotated - and the resolver asks it first. The three ways of finding a
 * type are therefore tried in this order:
 *
 * <ol>
 *   <li>the answer of the type checker, which is the authority;</li>
 *   <li>the type that the source writes, resolved the way the language
 *       resolves a name: the types of the same file, the types of the same
 *       package, the types that are imported;</li>
 *   <li>nothing at all. A type that is not found is not guessed.</li>
 * </ol>
 *
 * <p>A type that belongs to the standard library or to another library is not
 * a gap in the model: it is not part of the model and never was.
 */
final class KotlinResolver {

    /** The names that belong to the language and to its standard library. */
    private static final Set<String> AMBIENT_TYPES = Set.of(
            "Any", "Nothing", "Unit", "String", "CharSequence", "Int", "Long", "Short",
            "Byte", "Double", "Float", "Boolean", "Char", "Number", "Comparable",
            "Array", "IntArray", "LongArray", "DoubleArray", "FloatArray", "CharArray",
            "BooleanArray", "ByteArray", "ShortArray", "Collection", "List", "MutableList",
            "Set", "MutableSet", "Map", "MutableMap", "Iterable", "MutableIterable",
            "Sequence", "Iterator", "ListIterator", "Map.Entry", "Pair", "Triple",
            "Result", "Regex", "StringBuilder", "Throwable", "Exception",
            "RuntimeException", "IllegalArgumentException", "IllegalStateException",
            "UnsupportedOperationException", "NumberFormatException", "Error", "Enum",
            "Function", "Runnable", "Lazy", "IntRange", "LongRange", "CharRange",
            "Annotation", "Deprecated", "JvmStatic", "JvmField", "Suppress");

    /**
     * The scope of one file: the names that the file may use.
     *
     * @param file          the file
     * @param kotlinPackage the package the file declares
     * @param modelPackage  the package the file belongs to in the model
     * @param imports       the imported names, by their simple name
     * @param starImports   the packages that are imported as a whole
     * @param expectedTypes the names the file could refer to
     * @param fileTypes     the types the file declares, by their simple name
     */
    record FileScope(KtFile file,
                     String kotlinPackage,
                     PackageNode modelPackage,
                     Map<String, String> imports,
                     List<String> starImports,
                     Set<String> expectedTypes,
                     Map<String, TypeNode> fileTypes) {
    }

    /**
     * What a name resolved to.
     *
     * @param type  the type of the project, null when the name is not one
     * @param known whether the name was understood at all
     */
    record Resolution(TypeNode type, boolean known) {

        static final Resolution NOTHING = new Resolution(null, false);
    }

    /**
     * What a call reaches.
     *
     * @param name           the name of the called member
     * @param parameterCount the number of its parameters
     * @param declaringType  the type that declares it, null when it is a
     *                       top level function
     * @param declaringFqn   the qualified name of the declaring type
     * @param receiverType   the type of the receiver of the call
     */
    record CallInfo(String name,
                    int parameterCount,
                    TypeNode declaringType,
                    String declaringFqn,
                    TypeNode receiverType) {
    }

    private final KotlinModelBuilder builder;
    private final BindingContext bindingContext;

    /** The types of the project, by the name the compiler gives them. */
    private final Map<String, TypeNode> byCompilerName = new LinkedHashMap<>();
    /** The types of the project, by their simple name. */
    private final Map<String, List<TypeNode>> bySimpleName = new LinkedHashMap<>();
    /** The types of the project, by the package and the simple name. */
    private final Map<String, TypeNode> byPackageAndName = new LinkedHashMap<>();
    /** The package of the model that a Kotlin package belongs to. */
    private final Map<String, PackageNode> byKotlinPackage = new LinkedHashMap<>();

    KotlinResolver(KotlinModelBuilder builder, BindingContext bindingContext) {
        this.builder = builder;
        this.bindingContext = bindingContext;
    }

    /** Remembers a type of the project under the name the compiler gives it. */
    void register(TypeNode type, String compilerName, String kotlinPackage, String simpleName) {
        if (compilerName != null && !compilerName.isBlank()) {
            byCompilerName.putIfAbsent(compilerName, type);
        }
        if (kotlinPackage != null && simpleName != null) {
            byPackageAndName.putIfAbsent(kotlinPackage + "." + simpleName, type);
        }
        bySimpleName.computeIfAbsent(simpleName, key -> new ArrayList<>()).add(type);
    }

    /** Remembers the package of the model that a Kotlin package belongs to. */
    void registerPackage(String kotlinPackage, PackageNode modelPackage) {
        if (kotlinPackage == null || kotlinPackage.isBlank() || modelPackage == null) {
            return;
        }
        byKotlinPackage.putIfAbsent(kotlinPackage, modelPackage);
    }

    /** The package of the model that a Kotlin package belongs to. */
    PackageNode byKotlinPackage(String kotlinPackage) {
        return kotlinPackage == null ? null : byKotlinPackage.get(kotlinPackage);
    }

    /** Whether the compiler could type check the sources. */
    boolean hasAnalysis() {
        return bindingContext != null;
    }

    /** The type of the project that the compiler's name points at. */
    TypeNode byCompilerName(String compilerName) {
        return compilerName == null ? null : byCompilerName.get(compilerName);
    }

    /** The types of the project that share a simple name. */
    List<TypeNode> bySimpleName(String simpleName) {
        return bySimpleName.getOrDefault(simpleName, List.of());
    }

    /**
     * Finds the type that a written type reference names.
     *
     * @param reference the type as it was written
     * @param scope     the file the type was written in
     * @return what the name resolved to
     */
    Resolution resolve(KtTypeReference reference, FileScope scope) {
        if (reference == null) {
            return Resolution.NOTHING;
        }

        // The type checker knows the type; it is the authority.
        Resolution fromCompiler = resolveWithCompiler(reference);
        if (fromCompiler.type() != null) {
            return fromCompiler;
        }

        // The source writes the type down; the name is resolved the way the
        // language resolves a name.
        KtUserType user = userTypeOf(reference);
        if (user == null) {
            return fromCompiler;
        }
        TypeNode byName = resolveByName(user.getReferencedName(), scope);
        if (byName != null) {
            return new Resolution(byName, true);
        }

        // A collection names the type of what it holds, and that type is the
        // one the project depends on.
        KtTypeReference element = firstTypeArgument(user);
        if (element != null) {
            Resolution nested = resolve(element, scope);
            if (nested.type() != null) {
                return nested;
            }
        }
        return fromCompiler;
    }

    /**
     * Asks the type checker what a written type reference means.
     *
     * @param reference the type as it was written
     * @return what the compiler answered
     */
    private Resolution resolveWithCompiler(KtTypeReference reference) {
        if (bindingContext == null) {
            return Resolution.NOTHING;
        }
        KotlinType type = bindingContext.get(BindingContext.TYPE, reference);
        if (type == null) {
            return Resolution.NOTHING;
        }
        TypeNode node = typeToNode(type);
        if (node != null) {
            return new Resolution(node, true);
        }
        // The type is one of the standard library; the element it holds may
        // still be one of the project.
        for (org.jetbrains.kotlin.types.TypeProjection projection : type.getArguments()) {
            TypeNode element = typeToNode(projection.getType());
            if (element != null) {
                return new Resolution(element, true);
            }
        }
        return new Resolution(null, true);
    }

    /**
     * The type of the project that a Kotlin type denotes.
     */
    private TypeNode typeToNode(KotlinType type) {
        if (type == null) {
            return null;
        }
        ClassifierDescriptor classifier = type.getConstructor().getDeclarationDescriptor();
        if (!(classifier instanceof ClassDescriptor classDescriptor)) {
            return null;
        }
        return byCompilerName.get(DescriptorUtilsKt.getFqNameSafe(classDescriptor).toString());
    }

    /**
     * Resolves a name the way the language resolves it.
     *
     * <p>The types of the file itself come first, then the types of the
     * package of the file, then the types that are imported by their name,
     * then the types of the packages that are imported as a whole. A name
     * that only one type of the project carries is that type.
     *
     * @param simpleName the name as it was written
     * @param scope      the file the name was written in
     * @return the type, or null when the name is not one of the project
     */
    private TypeNode resolveByName(String simpleName, FileScope scope) {
        if (simpleName == null || simpleName.isBlank() || scope == null) {
            return null;
        }
        TypeNode inFile = scope.fileTypes().get(simpleName);
        if (inFile != null) {
            return inFile;
        }
        TypeNode inPackage = byPackageAndName.get(scope.kotlinPackage() + "." + simpleName);
        if (inPackage != null) {
            return inPackage;
        }
        String imported = scope.imports().get(simpleName);
        if (imported != null) {
            TypeNode node = byCompilerName.get(imported);
            if (node != null) {
                return node;
            }
        }
        for (String starImport : scope.starImports()) {
            TypeNode node = byCompilerName.get(starImport + "." + simpleName);
            if (node != null) {
                return node;
            }
        }
        List<TypeNode> candidates = bySimpleName.get(simpleName);
        if (candidates != null && candidates.size() == 1) {
            return candidates.get(0);
        }
        return null;
    }

    /**
     * The type of an expression, as the type checker knows it.
     *
     * @param expression the expression
     * @return the type of the project, or null when it is not one
     */
    TypeNode typeOf(KtExpression expression) {
        if (expression == null || bindingContext == null) {
            return null;
        }
        KotlinTypeInfo info = bindingContext.get(BindingContext.EXPRESSION_TYPE_INFO, expression);
        if (info == null) {
            return null;
        }
        return typeToNode(info.getType());
    }

    /**
     * What a call reaches.
     *
     * @param call the call
     * @return what the call reaches, or null when the compiler does not know
     */
    CallInfo resolveCall(KtCallExpression call) {
        if (call == null || bindingContext == null) {
            return null;
        }
        KtExpression callee = call.getCalleeExpression();
        KtNameReferenceExpression name = nameOf(callee);
        if (name == null) {
            return null;
        }
        DeclarationDescriptor descriptor = bindingContext.get(BindingContext.REFERENCE_TARGET, name);
        if (!(descriptor instanceof FunctionDescriptor function)) {
            return null;
        }
        TypeNode declaring = declaringTypeOf(function);
        String memberName = memberNameOf(function, declaring);
        int arity = function.getValueParameters().size();
        TypeNode holder = holderOfMember(declaring, memberName, arity);
        String declaringFqn = holder == null
                ? packageFqnOf(function)
                : holder.fqn();
        TypeNode receiver = receiverTypeOf(call);
        return new CallInfo(memberName, arity, holder, declaringFqn, receiver);
    }

    /**
     * What an operator expression reaches.
     *
     * <p>An operator call is a binary expression and not a call expression:
     * the compiler binds the operation itself to the function that carries
     * the operator. The name of that function is the name of the member in
     * the model, so the call reaches it the way any other call does.
     *
     * @param binary the operator expression
     * @return what the operator reaches, or null when the compiler does not
     *         know
     */
    CallInfo resolveOperator(KtBinaryExpression binary) {
        if (binary == null || bindingContext == null) {
            return null;
        }
        PsiElement operation = binary.getOperationReference();
        if (!(operation instanceof KtReferenceExpression reference)) {
            return null;
        }
        DeclarationDescriptor descriptor =
                bindingContext.get(BindingContext.REFERENCE_TARGET, reference);
        if (!(descriptor instanceof FunctionDescriptor function)) {
            // The operation is not a call: an assignment and the elvis
            // operator are not carried by a function.
            return null;
        }
        TypeNode declaring = declaringTypeOf(function);
        String declaringFqn = declaring == null
                ? packageFqnOf(function)
                : declaring.fqn();
        return new CallInfo(memberNameOf(function, declaring),
                function.getValueParameters().size(),
                declaring, declaringFqn, typeOf(binary.getLeft()));
    }

    /**
     * The name that the model gives to the member that a call reaches.
     *
     * <p>The compiler calls a constructor {@code <init>}, but the model
     * names every member of a type after the type itself, the way it names
     * the constructor of a Java class. A call to a constructor therefore
     * reaches the very member that the model holds.
     *
     * @param function  the function that the call reaches
     * @param declaring the type that declares it, null when it is a top
     *                  level function
     * @return the name of the member in the model
     */
    private String memberNameOf(FunctionDescriptor function, TypeNode declaring) {
        if (function instanceof ConstructorDescriptor && declaring != null) {
            return declaring.simpleName();
        }
        return function.getName().toString();
    }

    /**
     * The attribute that a name reaches, when the name is a property.
     *
     * <p>The compiler binds the references of a lambda whose parameter type
     * is inferred in a slice of its own, and the root binding context does
     * not hold them. A name that the compiler left unbound is therefore
     * looked for in the lambda it belongs to.
     *
     * @param reference the name
     * @return the type that owns the attribute and the name of the attribute
     */
    PropertyAccess resolveProperty(KtNameReferenceExpression reference) {
        if (reference == null || bindingContext == null) {
            return null;
        }
        DeclarationDescriptor descriptor =
                bindingContext.get(BindingContext.REFERENCE_TARGET, reference);
        if (descriptor instanceof VariableDescriptor variable) {
            TypeNode owner = declaringTypeOf(variable);
            if (owner == null) {
                return null;
            }
            String name = variable.getName().toString();
            TypeNode holder = holderOfField(owner, name);
            return new PropertyAccess(holder, name);
        }
        return resolvePropertyInLambda(reference);
    }

    /**
     * The attribute that a name reaches inside a lambda.
     *
     * <p>The compiler binds the references of a lambda whose parameter type
     * is inferred in a slice of its own, and the root binding context does
     * not hold them: the name of an attribute that such a lambda reads is
     * left unbound. The type of the attribute is recovered from the type of
     * its receiver, and the type of the receiver is the type of the
     * parameter of the lambda.
     *
     * @param reference the name
     * @return the type that owns the attribute and the name of the attribute
     */
    private PropertyAccess resolvePropertyInLambda(KtNameReferenceExpression reference) {
        KtDotQualifiedExpression qualified = selectorOf(reference);
        if (qualified == null) {
            return null;
        }
        TypeNode owner = ownerOfParameter(qualified.getReceiverExpression());
        if (owner == null) {
            return null;
        }
        String name = reference.getReferencedName();
        if (name == null || !builder.hasField(owner, name)) {
            // The type of the receiver does not hold the attribute, so the
            // name is not an attribute of the project.
            return null;
        }
        return new PropertyAccess(owner, name);
    }

    /**
     * The qualified expression whose selector is a name.
     *
     * @param reference the name
     * @return the qualified expression, or null when the name is not the
     *         selector of one
     */
    private KtDotQualifiedExpression selectorOf(KtNameReferenceExpression reference) {
        PsiElement parent = reference.getParent();
        if (parent instanceof KtDotQualifiedExpression qualified
                && qualified.getSelectorExpression() == reference) {
            return qualified;
        }
        return null;
    }

    /**
     * The type of the parameter of the lambda a receiver belongs to.
     *
     * @param receiver the receiver of an access
     * @return the type of the parameter, or null when the receiver is not
     *         the parameter of a lambda
     */
    private TypeNode ownerOfParameter(KtExpression receiver) {
        if (!(receiver instanceof KtNameReferenceExpression name)) {
            return null;
        }
        KtLambdaExpression lambda = lambdaOf(name);
        if (lambda == null || !isParameterOf(lambda, name)) {
            return null;
        }
        return elementTypeOf(lambda);
    }

    /**
     * The lambda an element belongs to.
     *
     * @param element the element
     * @return the innermost lambda around it, or null when there is none
     */
    private KtLambdaExpression lambdaOf(PsiElement element) {
        for (PsiElement parent = element.getParent(); parent != null;
                parent = parent.getParent()) {
            if (parent instanceof KtLambdaExpression lambda) {
                return lambda;
            }
        }
        return null;
    }

    /**
     * Whether a name is the parameter of a lambda.
     *
     * <p>A lambda that declares no parameter of its own has the implicit
     * one, which the language calls "it".
     *
     * @param lambda the lambda
     * @param name   the name
     * @return whether the name is the parameter of the lambda
     */
    private boolean isParameterOf(KtLambdaExpression lambda,
                                  KtNameReferenceExpression name) {
        List<KtParameter> parameters = lambda.getValueParameters();
        if (parameters.isEmpty()) {
            return "it".equals(name.getReferencedName());
        }
        if (parameters.size() != 1) {
            // A lambda that takes more than one parameter does not walk over
            // a collection, and the type of its parameters is not the type
            // of the elements of one.
            return false;
        }
        return parameters.get(0).getName().equals(name.getReferencedName());
    }

    /**
     * The type of the elements of the collection a lambda walks over.
     *
     * <p>The lambda is an argument of a call, and the receiver of that call
     * is the collection. The type of the elements is the type the source
     * writes down, and the language gives that type to the parameter of the
     * lambda.
     *
     * @param lambda the lambda
     * @return the type of the elements, or null when it is not known
     */
    private TypeNode elementTypeOf(KtLambdaExpression lambda) {
        KtCallExpression call = callOf(lambda);
        if (call == null) {
            return null;
        }
        KtExpression receiver = receiverOf(call);
        if (receiver == null) {
            return null;
        }
        KotlinType type = typeOfExpression(receiver);
        if (type == null || type.getArguments().isEmpty()) {
            return null;
        }
        return typeToNode(type.getArguments().get(0).getType());
    }

    /**
     * The call a lambda is an argument of.
     *
     * @param lambda the lambda
     * @return the call, or null when the lambda is not an argument of one
     */
    private KtCallExpression callOf(KtLambdaExpression lambda) {
        for (PsiElement parent = lambda.getParent(); parent != null;
                parent = parent.getParent()) {
            if (parent instanceof KtCallExpression call) {
                return call;
            }
            if (parent instanceof KtFunction) {
                return null;
            }
        }
        return null;
    }

    /**
     * The type of an expression, as the type checker knows it.
     */
    private KotlinType typeOfExpression(KtExpression expression) {
        if (expression == null || bindingContext == null) {
            return null;
        }
        KotlinTypeInfo info =
                bindingContext.get(BindingContext.EXPRESSION_TYPE_INFO, expression);
        return info == null ? null : info.getType();
    }

    /**
     * The property a name reaches.
     *
     * @param owner the type that owns the attribute
     * @param name  the name of the attribute
     */
    record PropertyAccess(TypeNode owner, String name) {
    }

    /**
     * The package that a top level member belongs to.
     *
     * @param descriptor the member
     * @return the qualified name of the package, or null when the member is
     *         not a top level one
     */
    private String packageFqnOf(DeclarationDescriptor descriptor) {
        DeclarationDescriptor container = descriptor.getContainingDeclaration();
        if (!(container instanceof PackageFragmentDescriptor fragment)) {
            return null;
        }
        PackageNode pkg = byKotlinPackage.get(
                DescriptorUtilsKt.getFqNameSafe(fragment).toString());
        return pkg == null ? null : pkg.fqn();
    }

    /**
     * The type that declares a member.
     *
     * @param descriptor the member
     * @return the type of the project, or null when the member is a top level
     *         function or belongs to another library
     */
    private TypeNode declaringTypeOf(DeclarationDescriptor descriptor) {
        if (descriptor == null) {
            return null;
        }
        DeclarationDescriptor container = descriptor.getContainingDeclaration();
        if (container instanceof ClassDescriptor classDescriptor) {
            return byCompilerName.get(DescriptorUtilsKt.getFqNameSafe(classDescriptor).toString());
        }
        return null;
    }

    /**
     * The type that declares a member.
     *
     * <p>The compiler hands the fake override of an inherited member when the
     * member is reached from a class that derives from it: the member
     * belongs to the base class, and the class that derives from it carries
     * the name only. The chain of the base classes is walked, and the type
     * that holds the member is the one that declares it.
     *
     * @param declaring the type the compiler named
     * @param name      the name of the member
     * @param arity     the number of parameters of the member
     * @return the type that declares the member, or the type the compiler
     *         named when no type of the chain declares it
     */
    private TypeNode holderOfMember(TypeNode declaring, String name, int arity) {
        if (declaring == null) {
            return null;
        }
        for (TypeNode current : hierarchyOf(declaring)) {
            for (BehaviouralNode member : current.members()) {
                if (member.simpleName().equals(name)
                        && member.parameterTypes().size() == arity) {
                    return current;
                }
            }
        }
        return declaring;
    }

    /**
     * The type that declares an attribute.
     *
     * <p>The attribute is held by the class that declares it, and a class
     * that derives from it reaches it the same way it reaches a member.
     *
     * @param declaring the type the compiler named
     * @param name      the name of the attribute
     * @return the type that declares the attribute, or the type the compiler
     *         named when no type of the chain holds it
     */
    private TypeNode holderOfField(TypeNode declaring, String name) {
        if (declaring == null) {
            return null;
        }
        for (TypeNode current : hierarchyOf(declaring)) {
            for (StructuralNode field : current.fields()) {
                if (field.simpleName().equals(name)) {
                    return current;
                }
            }
        }
        return declaring;
    }

    /**
     * A type and the types it inherits from, the type itself first.
     *
     * <p>The chain is walked the way the model holds it, and a type that is
     * met twice is met once.
     *
     * @param type the type to start from
     * @return the chain of the types
     */
    private List<TypeNode> hierarchyOf(TypeNode type) {
        List<TypeNode> chain = new ArrayList<>();
        collectHierarchy(type, chain, new LinkedHashSet<>());
        return chain;
    }

    /**
     * Collects a type and the types it inherits from.
     *
     * @param type  the type to collect
     * @param chain the chain the types are collected into
     * @param seen  the types that were met already
     */
    private void collectHierarchy(TypeNode type, List<TypeNode> chain, Set<String> seen) {
        if (type == null || !seen.add(type.fqn())) {
            return;
        }
        chain.add(type);
        for (TypeNode superType : type.superTypes()) {
            collectHierarchy(superType, chain, seen);
        }
    }

    /**
     * The name that a call names.
     *
     * @param callee the expression that is called
     * @return the name, or null when the call does not name one
     */
    static KtNameReferenceExpression nameOf(KtExpression callee) {
        if (callee instanceof KtNameReferenceExpression name) {
            return name;
        }
        if (callee instanceof KtDotQualifiedExpression qualified) {
            KtExpression selector = qualified.getSelectorExpression();
            return selector instanceof KtNameReferenceExpression name ? name : null;
        }
        return null;
    }

    /**
     * The expression a call is made on.
     *
     * <p>Kotlin writes a call on a receiver as a qualified expression whose
     * selector is the call: {@code a.b()} is a qualified expression, and the
     * call is its selector. The receiver is therefore the other side of that
     * expression.
     *
     * @param call the call
     * @return the receiver, or null when the call has none
     */
    static KtExpression receiverOf(KtCallExpression call) {
        PsiElement parent = call.getParent();
        if (parent instanceof KtDotQualifiedExpression qualified
                && qualified.getSelectorExpression() == call) {
            return qualified.getReceiverExpression();
        }
        return null;
    }

    /**
     * The type of the receiver of a call.
     */
    private TypeNode receiverTypeOf(KtCallExpression call) {
        KtExpression receiver = receiverOf(call);
        if (receiver == null) {
            return null;
        }
        return typeOf(receiver);
    }

    /**
     * The simple name of a written type reference.
     *
     * @param reference the type as it was written
     * @return the name, or null when the reference does not name a type
     */
    static String simpleNameOf(KtTypeReference reference) {
        KtUserType user = userTypeOf(reference);
        return user == null ? null : user.getReferencedName();
    }

    /**
     * The type a written type reference names, without its arguments.
     */
    private static KtUserType userTypeOf(KtTypeReference reference) {
        if (reference == null) {
            return null;
        }
        KtTypeElement element = reference.getTypeElement();
        while (element instanceof KtNullableType nullable) {
            element = nullable.getInnerType();
        }
        return element instanceof KtUserType user ? user : null;
    }

    /**
     * The first argument of a generic type.
     */
    private static KtTypeReference firstTypeArgument(KtUserType user) {
        List<KtTypeProjection> arguments = user.getTypeArguments();
        if (arguments.isEmpty()) {
            return null;
        }
        return arguments.get(0).getTypeReference();
    }

    /** Whether a name belongs to the language or to its standard library. */
    static boolean isAmbient(String simpleName) {
        return simpleName != null && AMBIENT_TYPES.contains(simpleName);
    }

    /** The types of the project, by their simple name. */
    Map<String, List<TypeNode>> simpleNameIndex() {
        return bySimpleName;
    }

    /** The types of the project, by the name the compiler gives them. */
    Map<String, TypeNode> compilerNameIndex() {
        return byCompilerName;
    }

    /** The package that a top level member belongs to, by its package name. */
    static Set<String> emptyNames() {
        return new LinkedHashSet<>();
    }
}
