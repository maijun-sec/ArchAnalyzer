#!/usr/bin/env python3
# Copyright (c) 2026 maijun
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.

"""Dump the facts about a Python project that the architecture analyzer needs.

The analyzer is written in Java, but Python has an authoritative parser
already: the one that runs the code. This script uses it, so the facts the
analyzer works on are the facts CPython sees - not the facts of a
hand-written approximation.

The output is a JSON document with one entry per file. The Java frontend
projects it onto the language-agnostic model; it never reads Python source
itself.

Usage:
    python ast_dump.py <source-root> <output.json>

The script never fails the whole run because of one broken file: a file that
cannot be parsed is reported in the "errors" section and the rest of the
project is still dumped.
"""

import ast
import json
import os
import re
import sys

# The statement that declares a type alias (PEP 695). The statement is
# there since Python 3.12, and the script may run on an older one.
TYPE_ALIAS = getattr(ast, "TypeAlias", ())

# Directories that hold no project code.
SKIPPED_DIRECTORIES = {
    ".git", ".hg", ".svn", ".tox", ".nox", ".venv", "venv", "env",
    "__pycache__", ".mypy_cache", ".pytest_cache", ".ruff_cache",
    "site-packages", "node_modules", "build", "dist", ".eggs",
}

# The name of a module: a path of names, as "xml.etree.ElementTree".
MODULE_NAME = re.compile(r"[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*")

# Decorators that make a method an attribute accessor.
ACCESSOR_DECORATORS = {"property", "cached_property", "setter", "deleter"}

# The builtins that write or read an attribute whose name the source
# spells out as a literal: "setattr(order, 'total', 3)" writes the
# attribute "total" of the object, and "getattr(order, 'total')" reads it.
DYNAMIC_ATTRIBUTE_BUILTINS = ("setattr", "getattr", "delattr")

# The types of the standard library. They belong to Python itself and not to
# the model of a project, so a reference to one of them is not a gap in it.
BUILTIN_TYPES = {
    "list", "dict", "set", "frozenset", "tuple",
    "str", "int", "float", "bool", "bytes",
}

# The types of the standard library that a module of their own holds. The
# call "collections.deque()" builds the deque of the standard library, and
# the model of a project holds no class of that name.
BUILTIN_DOTTED_TYPES = {
    "collections.deque",
}

# The bases of the "enum" module of the standard library. A class that
# derives from one of them is an enum, and the machinery of the module
# gives it the attributes of an enum.
ENUM_BASES = frozenset({
    "Enum", "IntEnum", "StrEnum", "Flag", "IntFlag", "ReprEnum",
})


def infer_builtin(node):
    """The name of the builtin type an expression builds, or None.

    A list, a dictionary and the other builtin containers belong to the
    standard library. Saying which one of them an expression builds tells the
    frontend that the object is outside the model of the project, and that
    the model does not miss it.

    A builtin type that is called, as in "list()", is a builtin too: the
    call builds an object of that type.
    """
    if node is None:
        return None
    if isinstance(node, ast.List):
        return "list"
    if isinstance(node, ast.Dict):
        return "dict"
    if isinstance(node, ast.Set):
        return "set"
    if isinstance(node, ast.Tuple):
        return "tuple"
    if isinstance(node, ast.Constant):
        value = node.value
        # A boolean is an integer as well, so it is looked at first.
        if isinstance(value, bool):
            return "bool"
        if isinstance(value, str):
            return "str"
        if isinstance(value, bytes):
            return "bytes"
        if isinstance(value, int):
            return "int"
        if isinstance(value, float):
            return "float"
        return None
    if isinstance(node, ast.Call):
        function = node.func
        if isinstance(function, ast.Name) and function.id in BUILTIN_TYPES:
            return function.id
        if isinstance(function, ast.Attribute):
            # A type of the standard library that a module of its own holds:
            # "collections.deque()" builds the deque of the standard library.
            dotted = dotted_name_of(function)
            if dotted is not None and dotted in BUILTIN_DOTTED_TYPES:
                return dotted.rsplit(".", 1)[-1]
    return None


def dotted_name_of(node):
    """The name of an attribute with the names in front of it.

    The name is None when the attribute is not a plain path of names,
    as the one of "type(typing.Protocol)" is not.
    """
    parts = []
    current = node
    while isinstance(current, ast.Attribute):
        parts.append(current.attr)
        current = current.value
    if not isinstance(current, ast.Name):
        return None
    parts.append(current.id)
    return ".".join(reversed(parts))


def keyword_names_of(node):
    """The names of the keyword arguments of a call.

    A keyword argument names the parameter it stands for: "f(base=Mixin)"
    names the parameter "base". A body that builds a class gives it the
    attributes that the keyword arguments of its call sites name, and the
    names are what tells it which attributes those are.
    """
    return [keyword.arg for keyword in node.keywords
            if keyword.arg is not None]


def unpacked_names_of(node):
    """The names of the dictionaries a call unpacks.

    A call that unpacks a dictionary passes every key of it: "f(**options)"
    passes the keys of "options". The name is kept when the dictionary is
    named, and the body of the member the call stands in says what the
    keys of that name are.
    """
    names = []
    for keyword in node.keywords:
        if keyword.arg is not None:
            continue
        text = text_of_node(keyword.value)
        if text is not None and text.isidentifier():
            names.append(text)
    return names


def module_of_call(node):
    """The name of the module that a call returns, when the call takes it.

    A call may take the name of a module and return it: "import_fresh_module
    ('xml.etree.ElementTree')" returns the module "xml.etree.ElementTree".
    The name of the module is the first argument of the call, and it is a
    string literal. A literal that is not the name of a module names none,
    and the frontend looks the name up among the modules of the project.
    """
    if not isinstance(node, ast.Call) or not node.args:
        return None
    first = node.args[0]
    if not isinstance(first, ast.Constant) or not isinstance(first.value, str):
        return None
    if not MODULE_NAME.fullmatch(first.value):
        return None
    return first.value


def text_of_node(node):
    """The source text of an expression, or None."""
    if node is None:
        return None
    try:
        text = ast.unparse(node)
    except Exception:
        return None
    return text if text else None


def settle_field_types(fields):
    """The type of an attribute that the source writes in several places.

    An attribute that the source writes once holds the value it is given
    there, and the type of that value is the type of the attribute. An
    attribute that the source writes in several places holds one of the
    values, and the model holds no type for it: the type of one of the
    values is not the type of the attribute, and the absence of a member
    of that type is no gap in the model.

    An annotation says what the attribute holds, and it says so whatever
    the other writes of the attribute say.
    """
    by_name = {}
    for field in fields:
        by_name.setdefault(field.get("name"), []).append(field)
    for entries in by_name.values():
        if len(entries) < 2:
            continue
        declared = [entry for entry in entries if entry.get("declared")]
        if declared:
            for entry in entries:
                if entry is not declared[0]:
                    entry["type"] = None
            continue
        first = entries[0].get("type")
        for entry in entries:
            if entry.get("type") != first:
                first = None
                break
        if first is None:
            for entry in entries:
                entry["type"] = None


class FileDumper(ast.NodeVisitor):
    """Collects the facts of one module."""

    def __init__(self, path, source):
        self.path = path
        self.source = source
        self.classes = []
        self.functions = []
        self.globals = []
        # The names that the module binds to a class that it creates at run
        # time.
        self.runtime_classes = []
        self.imports = []
        # The attributes that the module gives to the classes of its own.
        self.class_fields = []
        # The calls that the module itself makes. A call may hand a class
        # of the module to a helper that gives the class an attribute.
        self.helper_calls = []
        # The calls that the module itself makes, as facts of their own. A
        # module may build a class at run time with "type(name, bases, ns)",
        # and the classes it puts the class together with are the ones the
        # frontend has to know.
        self.calls = []
        # The functions that the classes of the module take as their
        # constructor, and the classes that take them.
        self.constructors = {}
        # The names that the module declares itself. A call to a name that
        # the module declares is not the call of the standard library.
        self.module_names = set()
        # The classes that the module builds with the factory of the
        # standard library, by the name they are bound to.
        self.tuple_aliases = {}
        # The names that the module binds to its globals by a loop that
        # goes over a literal of names.
        self.global_names = {}
        # The names that the module binds by an import of typing.
        self.typing_names = set()
        # The names that the module binds to the marker of typing.
        self.no_type_check_names = set()
        # The objects whose members the module hands on to its own
        # namespace.
        self.reexports = []
        # The names that the module binds with an assignment. The names
        # that it binds in another shape are recorded apart, and a name
        # is a global of the module all the same.
        self.recorded_global_names = set()

    # ---- module level -------------------------------------------------

    def collect_runtime_classes(self, tree):
        """The names that the module binds to a class it creates at run time.

        The machinery of the enum creates a class and binds it in the module
        that asks for it: "_IntFlag._convert_('Options', __name__, ...)"
        binds the name "Options" to a class that the source does not write
        down. A class of the project that carries the same simple name is a
        different class.
        """
        for node in ast.walk(tree):
            if not isinstance(node, ast.Call):
                continue
            function = node.func
            if not isinstance(function, ast.Attribute):
                continue
            if function.attr != "_convert_":
                continue
            if len(node.args) < 2:
                continue
            name = node.args[0]
            module = node.args[1]
            if not isinstance(name, ast.Constant):
                continue
            if not isinstance(name.value, str):
                continue
            if not isinstance(module, ast.Name) or module.id != "__name__":
                continue
            if name.value not in self.runtime_classes:
                self.runtime_classes.append(name.value)

    def collect_import(self, node, fallback=False):
        """Records an import statement of the module.

        Only the imports of the module itself are recorded. An import inside
        a function is a local one: it binds a name in the body of that
        function, and it is not a dependency of the module on another one.

        An import in the arm of an "except" clause is a fallback: it binds
        the name only when the import before it failed.
        """
        self.imports.extend(import_records(node, fallback))

    def visit_ClassDef(self, node):
        self.dump_class(node)

    def visit_Expr(self, node):
        """Records the object whose members the module hands on.

        A module may hand the members of an object on to its own namespace:
        "globals().update((name, getattr(context._default_context, name)) for
        name in __all__)" binds the name of every member of the context to
        the module. The object is what the module re-exports, and the model
        has to know it to find the members behind the names.
        """
        source = self.reexport_source(node)
        if source is not None:
            self.reexports.append({
                "source": source,
                "line": node.lineno,
            })
        self.generic_visit(node)

    def reexport_source(self, node):
        """The object whose members the module hands on to itself.

        The module hands the members on with a call of the globals of the
        module: "globals().update(...)" binds every name of the pairs it is
        handed. The pairs name the object whose members they are: "(name,
        getattr(context._default_context, name))" names the members of the
        context.
        """
        if not isinstance(node, ast.Expr):
            return None
        value = node.value
        if not isinstance(value, ast.Call):
            return None
        function = value.func
        if not isinstance(function, ast.Attribute) or function.attr != "update":
            return None
        container = function.value
        if not isinstance(container, ast.Call):
            return None
        if not isinstance(container.func, ast.Name) \
                or container.func.id != "globals":
            return None
        if len(value.args) != 1:
            return None
        held = self.reexported_object(value.args[0])
        if held is None:
            return None
        return self.text_of(held)

    def reexported_object(self, argument):
        """The object that the pairs of the re-export name.

        The pairs are the elements of a generator or of a list, and every
        pair names the object whose member it binds: "(name,
        getattr(context._default_context, name))" names the context.
        """
        if isinstance(argument, ast.GeneratorExp):
            element = argument.elt
        elif isinstance(argument, ast.List):
            element = argument.elts[0] if argument.elts else None
        else:
            return None
        if not isinstance(element, ast.Tuple) or len(element.elts) != 2:
            return None
        value = element.elts[1]
        if not isinstance(value, ast.Call):
            return None
        if not isinstance(value.func, ast.Name) or value.func.id != "getattr":
            return None
        if not value.args:
            return None
        return value.args[0]

    def visit_FunctionDef(self, node):
        member, nested = self.dump_callable(node, static=False)
        self.functions.append(member)
        # A definition that the body of the function declares is a function
        # of the module as well: the name of that function carries the name
        # of the function that holds it.
        self.functions.extend(nested)

    def visit_AsyncFunctionDef(self, node):
        member, nested = self.dump_callable(node, static=False)
        self.functions.append(member)
        self.functions.extend(nested)

    def collect_constructors(self, tree):
        """Records the functions that the classes take as their constructor.

        A class may take its constructor from a function of the module:
        "partialmethod.__new__ = _partial_new". The function builds the
        object of the class, and the attributes that it writes on the
        object are the instance attributes of the class.
        """
        for statement in tree.body:
            if not isinstance(statement, ast.ClassDef):
                continue
            for inner in statement.body:
                if not isinstance(inner, ast.Assign):
                    continue
                if not isinstance(inner.value, ast.Name):
                    continue
                for target in inner.targets:
                    if not isinstance(target, ast.Name):
                        continue
                    if target.id not in ("__new__", "__init__"):
                        continue
                    self.constructors.setdefault(
                        inner.value.id, []).append(statement.name)

    def collect_module_names(self, tree):
        """Records the names that the module declares itself.

        A module may declare a name that the standard library declares
        too: "def namedtuple(...)" is a function of the module, and not
        the factory of the standard library.
        """
        for statement in tree.body:
            if isinstance(statement, (ast.FunctionDef, ast.AsyncFunctionDef)):
                self.module_names.add(statement.name)
            elif isinstance(statement, ast.ClassDef):
                self.module_names.add(statement.name)
                for inner in statement.body:
                    if isinstance(inner, ast.ClassDef):
                        self.module_names.add(inner.name)

    def collect_tuple_aliases(self, tree):
        """Records the classes that the module builds with the factory.

        A module may build a class with the factory of the standard
        library and bind it to a name: "Point = namedtuple('Point', 'x y')".
        The class derives from "tuple" and holds one attribute for every
        name that the factory is given.
        """
        for statement in tree.body:
            if not isinstance(statement, ast.Assign):
                continue
            names = self.named_tuple_fields(statement.value)
            if names is None:
                continue
            for target in statement.targets:
                if isinstance(target, ast.Name):
                    self.tuple_aliases[target.id] = names

    def named_tuple_fields(self, node):
        """The attributes that the factory of the standard library gives.

        The factory builds a class that derives from "tuple" and holds one
        attribute for every name that it is given: "namedtuple('Point',
        'x y')" holds the attributes "x" and "y". The names may be
        written down in a string or in a literal of strings.

        The factory that the module declares itself is not the one of the
        standard library, and the call builds no class of the standard
        library at all.

        :param node: the expression that may build the class
        :return: the names of the attributes, or None when the expression
                 builds no class with the factory
        """
        if not isinstance(node, ast.Call):
            return None
        function = node.func
        if isinstance(function, ast.Name):
            if function.id != "namedtuple" or function.id in self.module_names:
                return None
        elif isinstance(function, ast.Attribute):
            if function.attr != "namedtuple":
                return None
        else:
            return None
        if len(node.args) < 2:
            return None
        return self.names_of_literal(node.args[1])

    def names_of_literal(self, node):
        """The names that a literal holds.

        A literal of strings holds one name per string: "('x', 'y')" holds
        the names "x" and "y". A string holds the names that stand
        between its spaces: "'x y'" holds the names "x" and "y".
        """
        if isinstance(node, ast.Constant) and isinstance(node.value, str):
            return [part for part in node.value.replace(",", " ").split() if part]
        if isinstance(node, (ast.List, ast.Tuple)):
            names = []
            for element in node.elts:
                if isinstance(element, ast.Constant) \
                        and isinstance(element.value, str):
                    names.append(element.value)
            return names
        return []

    def collect_typing_names(self, tree):
        """Records the names that the module binds by an import of typing.

        A class may derive from the named tuple of typing or from the
        typed dictionary of it, and the module may bind the name of it by
        an import: "from typing import NamedTuple" binds the name
        "NamedTuple" to the named tuple. The names of typing_extensions
        are the names of typing: the module hands them out again.
        """
        for statement in tree.body:
            if not isinstance(statement, ast.ImportFrom):
                continue
            if statement.module not in ("typing", "typing_extensions"):
                continue
            for alias in statement.names:
                self.typing_names.add(alias.asname or alias.name)
                if alias.name == "no_type_check":
                    # The marker of typing may be bound under another name:
                    # "from typing import no_type_check as marker".
                    self.no_type_check_names.add(alias.asname or alias.name)

    def collect_global_names(self, tree):
        """Records the names that the module binds to its globals.

        A module may bind its globals by name: "globals()[name] = value"
        binds the global that stands for the name. The names are written
        down in a literal that a loop of the module goes over, and the
        module holds a global for every one of them.
        """
        literals = {}
        for statement in tree.body:
            if not isinstance(statement, ast.Assign):
                continue
            names = self.names_of_literal(statement.value)
            if not names:
                continue
            for target in statement.targets:
                if isinstance(target, ast.Name):
                    literals[target.id] = names
        for statement in tree.body:
            if not isinstance(statement, ast.For):
                continue
            target = statement.target
            if not isinstance(target, ast.Name):
                continue
            iterated = statement.iter
            if not isinstance(iterated, ast.Name):
                continue
            names = literals.get(iterated.id)
            if names:
                self.global_names[target.id] = names

    def global_by_name(self, target, node):
        """The global that the module binds under a name of a literal.

        A module may bind its globals by name: "globals()[name] = value"
        binds the global that stands for the name. The name is one of the
        names that a literal holds, and the module holds a global for
        every one of them.
        """
        container = target.value
        if not isinstance(container, ast.Call):
            return
        function = container.func
        if not isinstance(function, ast.Name) or function.id != "globals":
            return
        key = target.slice
        if not isinstance(key, ast.Name):
            return
        names = self.global_names.get(key.id)
        if not names:
            return
        for name in names:
            self.globals.append({
                "name": name,
                "type": None,
                "value": None,
                "module": None,
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })

    def visit_Call(self, node):
        """Records a call that the module itself makes.

        A module may hand a class of its own to a helper that gives the
        class an attribute at run time: "defproperty(Node, 'localName')"
        gives the attribute "localName" to the class "Node". The calls of
        the bodies of the classes and of the functions are not the calls of
        the module, and the visitor does not reach them.
        """
        if isinstance(node.func, ast.Name):
            self.helper_calls.append({
                "name": node.func.id,
                "arguments": [self.text_of(argument)
                              for argument in node.args],
                "line": node.lineno,
            })
            self.calls.append({
                "name": node.func.id,
                "owner": None,
                "line": node.lineno,
                "args": len(node.args) + len(node.keywords),
                "arguments": [self.text_of(argument)
                              for argument in node.args],
                "keywords": keyword_names_of(node),
                "unpacked": unpacked_names_of(node),
            })
        elif isinstance(node.func, ast.Attribute):
            self.calls.append({
                "name": node.func.attr,
                "owner": self.text_of(node.func.value),
                "line": node.lineno,
                "args": len(node.args) + len(node.keywords),
                "arguments": [self.text_of(argument)
                              for argument in node.args],
                "keywords": keyword_names_of(node),
                "unpacked": unpacked_names_of(node),
            })
        self.generic_visit(node)

    def visit_Assign(self, node):
        for target in node.targets:
            if isinstance(target, ast.Name):
                self.recorded_global_names.add(target.id)
                self.globals.append({
                    "name": target.id,
                    "type": self.annotation_of(node),
                    # The value may name a type, as "Alias = Base" does. The
                    # frontend follows such a name when it looks for a type.
                    "value": self.text_of(node.value),
                    # The value may name a module, as "import_fresh_module
                    # ('xml.etree.ElementTree')" does. The frontend follows
                    # such a name when it looks for a module.
                    "module": module_of_call(node.value),
                    "line": node.lineno,
                    "end": getattr(node, "end_lineno", node.lineno),
                })
            elif isinstance(target, (ast.Tuple, ast.List)):
                # The assignment binds several names at once, and each of
                # them is a global of the module: "KEEP, CONFORM, STRICT
                # = 0, 1, 2" declares three globals.
                values = []
                if isinstance(node.value, (ast.Tuple, ast.List)):
                    values = node.value.elts
                for index, element in enumerate(target.elts):
                    if not isinstance(element, ast.Name):
                        continue
                    self.recorded_global_names.add(element.id)
                    value = None
                    if index < len(values):
                        # The value of the name is the element of the
                        # value that stands in the same place.
                        value = self.text_of(values[index])
                    self.globals.append({
                        "name": element.id,
                        "type": None,
                        "value": value,
                        "module": None,
                        "line": node.lineno,
                        "end": getattr(node, "end_lineno", node.lineno),
                    })
            elif isinstance(target, ast.Attribute):
                self.class_fields.append(self.class_field(target, node))
            elif isinstance(target, ast.Subscript):
                # The module may bind its globals by name:
                # "globals()[name] = value".
                self.global_by_name(target, node)
        self.generic_visit(node)

    def class_field(self, target, node):
        """The attribute that a module gives to a class.

        A module may give an attribute to a class of its own:
        "IPv4Address._constants = _IPv4Constants" gives the attribute
        "_constants" to the class "IPv4Address". The attribute is a class
        attribute, and the class holds it all the same.

        The target must be the plain name of a class and an attribute of
        it: "a.b.attr = value" gives the attribute to an object of the
        code, and not to a class of the module, and the module declares no
        class of that name.
        """
        if not isinstance(target.value, ast.Name):
            return None
        return (target.value.id, {
            "name": target.attr,
            "static": True,
            # The value may name a type, as "Alias = Base" does.
            "type": self.text_of(node.value),
            "builtin": infer_builtin(node.value),
            "line": node.lineno,
            "end": getattr(node, "end_lineno", node.lineno),
        })

    def visit_AnnAssign(self, node):
        if isinstance(node.target, ast.Name):
            self.recorded_global_names.add(node.target.id)
            self.globals.append({
                "name": node.target.id,
                "type": self.annotation_of(node),
                # The value may name a type, as "Alias = Base" does. The
                # frontend follows such a name when it looks for a type.
                "value": self.text_of(node.value),
                # The value may name a module, as "import_fresh_module
                # ('xml.etree.ElementTree')" does. The frontend follows
                # such a name when it looks for a module.
                "module": module_of_call(node.value),
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
        elif isinstance(node.target, ast.Attribute):
            self.class_fields.append(self.class_field(node.target, node))
        self.generic_visit(node)

    def visit_AugAssign(self, node):
        """Records the attribute that a module adds to a class of its own.

        A module may add to an attribute of a class of its own:
        "Reader.read_count += 1" gives the attribute "read_count" to the
        class "Reader". The attribute is a class attribute, and the class
        holds it all the same.
        """
        if isinstance(node.target, ast.Attribute):
            self.class_fields.append(self.class_field(node.target, node))
        self.generic_visit(node)

    def collect_module_bindings(self, tree):
        """Records the names that the module binds outside of an assignment.

        A module binds a name in more shapes than an assignment: a loop
        binds the name it goes over ("for line in lines:"), a "with"
        binds the name of the file it opens ("with open(path) as
        handle:"), an "except" clause binds the name of the exception it
        caught ("except ValueError as error:") and an augmented
        assignment binds the name it adds to ("total += 1"). Every one of
        them makes a global of the module, and the code that reads the
        name reads a global.
        """
        for name, binding in module_bindings(tree).items():
            if name in self.recorded_global_names:
                # The assignment that binds the name was already
                # recorded, and it carries more than the name does.
                continue
            self.recorded_global_names.add(name)
            self.globals.append({
                "name": name,
                "type": binding["type"],
                "value": None,
                "module": None,
                "line": binding["line"],
                "end": binding["line"],
            })

    def apply_class_fields(self):
        """Gives the attributes that the module gives to its classes.

        A module may give an attribute to a class of its own:
        "IPv4Address._constants = _IPv4Constants" gives the attribute
        "_constants" to the class "IPv4Address". The attribute belongs to
        the class, and the class holds it all the same.
        """
        if not self.class_fields:
            return
        byName = {}
        for definition in self.classes:
            byName.setdefault(definition["name"], []).append(definition)
        for entry in self.class_fields:
            if entry is None:
                # The target is not the name of a class and an attribute
                # of it, and the attribute belongs to no class.
                continue
            holder, field = entry
            for definition in byName.get(holder, []):
                definition["fields"].append(field)

    def apply_field_types(self):
        """Settles the type of the attributes that the classes hold.

        An attribute that the source writes in several places holds one of
        the values, and the model holds no type for it.
        """
        for definition in self.classes:
            settle_field_types(definition["fields"])

    # ---- classes -------------------------------------------------------

    def class_body(self, body):
        """The statements of a class body, the conditional ones included.

        A class body may hold its members under a condition - "if
        sys.version_info < (3, 11):" - and the member is a member of the
        class all the same: the condition says when it is there, and not
        whether it is.
        """
        out = []
        for statement in body:
            if isinstance(statement, ast.If):
                out.extend(self.class_body(statement.body))
                out.extend(self.class_body(statement.orelse))
                continue
            if isinstance(statement, (ast.For, ast.AsyncFor, ast.While)):
                out.extend(self.class_body(statement.body))
                out.extend(self.class_body(statement.orelse))
                continue
            if isinstance(statement, (ast.With, ast.AsyncWith)):
                out.extend(self.class_body(statement.body))
                continue
            if isinstance(statement, (ast.Try, ast.TryStar)):
                out.extend(self.class_body(statement.body))
                for handler in statement.handlers:
                    out.extend(self.class_body(handler.body))
                out.extend(self.class_body(statement.orelse))
                out.extend(self.class_body(statement.finalbody))
                continue
            out.append(statement)
        return out

    def class_literals_of(self, node):
        """The literals that the body of a class holds.

        A class may hold the names it works with in a literal:
        "ATTRS = ['action', 'type']" holds the names of the attributes
        that the class gives to its instances. A loop of a method may go
        over that literal, and the names it binds are then the names the
        literal holds.
        """
        found = {}
        for statement in self.class_body(node.body):
            if isinstance(statement, ast.Assign):
                for target in statement.targets:
                    if isinstance(target, ast.Name):
                        found[target.id] = statement.value
            elif isinstance(statement, ast.AnnAssign):
                if isinstance(statement.target, ast.Name):
                    found[statement.target.id] = statement.value
        return {name: value for name, value in found.items()
                if isinstance(value, (ast.List, ast.Tuple, ast.Set))}

    def slots_of(self, value, statement):
        """The attributes that the slots of a class declare.

        A class that declares its slots holds an attribute for every name
        of them: "__slots__ = ('int', 'is_safe')" declares the attributes
        "int" and "is_safe". The slots that the interpreter adds itself
        are no attributes of the class.
        """
        out = []
        names = []
        if isinstance(value, (ast.Tuple, ast.List)):
            names = [element.value for element in value.elts
                     if isinstance(element, ast.Constant)
                     and isinstance(element.value, str)]
        elif isinstance(value, ast.Constant) and isinstance(value.value, str):
            names = [value.value]
        elif isinstance(value, ast.Dict):
            # The slots may be written as a mapping: "__slots__ =
            # {'power': 'measured in kilowatts'}" declares the
            # attribute "power" and holds its docstring.
            names = [key.value for key in value.keys
                     if isinstance(key, ast.Constant)
                     and isinstance(key.value, str)]
        for name in names:
            if name in ("__dict__", "__weakref__"):
                continue
            out.append({
                "name": name,
                "static": False,
                "type": None,
                "builtin": None,
                "line": statement.lineno,
                "end": getattr(statement, "end_lineno", statement.lineno),
            })
        return out

    def simple_name(self, node):
        """The name of a type as it was written, without its module.

        "IntEnum" and "enum.IntEnum" name the same class of the standard
        library, and the frontend only needs the name of it.
        """
        if isinstance(node, ast.Name):
            return node.id
        if isinstance(node, ast.Attribute):
            return node.attr
        return None

    def is_data_class(self, node):
        """Whether the class is a data class of the standard library.

        A data class is a class that the decorator of the standard library
        builds: "@dataclass" decorates the class itself, and
        "@dataclass(frozen=True)" decorates it with arguments.
        """
        for decorator in node.decorator_list:
            if isinstance(decorator, ast.Call):
                if self.simple_name(decorator.func) == "dataclass":
                    return True
            elif self.simple_name(decorator) == "dataclass":
                return True
        return False

    def generates_constructor(self, node):
        """Whether the decorator builds the constructor of the class.

        The decorator builds the constructor unless it is told not to
        ("@dataclass(init=False)"), and the constructor that the body of the
        class writes itself is the one that stays.
        """
        for decorator in node.decorator_list:
            if not isinstance(decorator, ast.Call):
                continue
            if self.simple_name(decorator.func) != "dataclass":
                continue
            for keyword in decorator.keywords:
                if keyword.arg != "init":
                    continue
                if isinstance(keyword.value, ast.Constant):
                    if keyword.value.value is False:
                        return False
        for statement in self.class_body(node.body):
            if not isinstance(statement, (ast.FunctionDef,
                                          ast.AsyncFunctionDef)):
                continue
            if statement.name == "__init__":
                # The body of the class writes the constructor itself, and
                # the decorator keeps it.
                return False
        return True

    def is_class_variable(self, annotation):
        """Whether the annotation says that the attribute belongs to the class.

        "ClassVar" is the marker of the standard library for an attribute of
        the class itself, and a data class keeps it one.
        """
        if not annotation:
            return False
        value = annotation.strip()
        return value == "ClassVar" or value.startswith("ClassVar[")

    def generated_constructor(self, node, instance_fields):
        """The constructor that the decorator of a data class builds.

        The constructor takes the fields of the class, one parameter for each
        of them, and the type of the parameter is the type the field
        carries.
        """
        parameters = []
        for attribute in instance_fields:
            parameters.append({
                "name": attribute["name"],
                "type": attribute["type"],
            })
        return {
            "name": "__init__",
            # The constructor is built by the decorator and it is written
            # nowhere: it holds no line of the source, and the lines of the
            # class belong to the class.
            "line": node.lineno,
            "end": node.lineno - 1,
            "async": False,
            "static": False,
            "constructor": True,
            "accessor": False,
            "decorators": [],
            "dynamicAttributes": False,
            "receiver": "self",
            "params": parameters,
            "returns": None,
            "decisions": [],
            "blocks": [],
            "calls": [],
            "chains": [],
            "reads": [],
            "writes": [],
            "vars": [],
            "globalReads": [],
            "globalWrites": [],
            "selfFields": [],
            "givesAttributes": [],
            "imports": [],
        }

    def is_enum_class(self, node):
        """Whether the class is an enum of the standard library.

        An enum is a class that derives from one of the bases of the
        "enum" module, as "class Status(IntEnum)" is, or one that a
        decorator builds as one: "@_simple_enum(StrEnum)".
        """
        for base in node.bases:
            if self.simple_name(base) in ENUM_BASES:
                return True
        for decorator in node.decorator_list:
            if isinstance(decorator, ast.Call):
                for argument in decorator.args:
                    if self.simple_name(argument) in ENUM_BASES:
                        return True
            elif self.simple_name(decorator) in ENUM_BASES:
                return True
        return False

    def is_named_tuple_base(self, node):
        """Whether the base is the named tuple of typing.

        A class may derive from the named tuple of typing: "class
        Pair(typing.NamedTuple):" builds a class that derives from "tuple"
        and holds the attributes that the body of the class declares.
        """
        if isinstance(node, ast.Attribute):
            return node.attr == "NamedTuple" \
                and self.dotted_name(node) == "typing.NamedTuple"
        if isinstance(node, ast.Name):
            return node.id == "NamedTuple" and node.id in self.typing_names
        return False

    def is_typed_dict_base(self, base):
        """Whether the base is the typed dictionary of typing.

        A class may derive from the typed dictionary of typing: "class
        Movie(TypedDict):" declares the keys of a dictionary. The name may
        be bound by an import of typing or of typing_extensions, or it may
        carry the module in front of it.
        """
        if isinstance(base, ast.Attribute):
            dotted = self.dotted_name(base)
            return base.attr == "TypedDict" and dotted in (
                "typing.TypedDict", "typing_extensions.TypedDict")
        if isinstance(base, ast.Name):
            return base.id == "TypedDict" and base.id in self.typing_names
        return False

    def is_typed_dict(self, node):
        """Whether the class is a typed dictionary of the standard library.

        A typed dictionary declares the keys of a dictionary: the fields of
        the class are the attributes of the instances of it, and the class
        it builds is a dictionary.
        """
        for base in node.bases:
            if self.is_typed_dict_base(base):
                return True
        return False

    def disables_match_args(self, node):
        """Whether the decorator of the data class is told not to write
        the match arguments of the class.

        The decorator writes the names of the fields that the pattern
        matching of the language uses on the class, unless it is told not
        to ("@dataclass(match_args=False)").
        """
        for decorator in node.decorator_list:
            if not isinstance(decorator, ast.Call):
                continue
            if self.simple_name(decorator.func) != "dataclass":
                continue
            for keyword in decorator.keywords:
                if keyword.arg != "match_args":
                    continue
                if isinstance(keyword.value, ast.Constant):
                    if keyword.value.value is False:
                        return True
        return False

    def is_no_type_check(self, node):
        """Whether the class carries the marker of typing.

        The decorator of the standard library writes the marker of it on
        the class it decorates: "typing.no_type_check" writes
        "__no_type_check__" on the class and on the members of it. The
        project does not write the marker down, so the model holds no
        attribute for it.
        """
        for decorator in node.decorator_list:
            if isinstance(decorator, ast.Call):
                decorator = decorator.func
            if isinstance(decorator, ast.Attribute):
                if decorator.attr != "no_type_check":
                    continue
                dotted = self.dotted_name(decorator)
                if dotted in ("typing.no_type_check",
                              "typing_extensions.no_type_check"):
                    return True
            elif isinstance(decorator, ast.Name):
                if decorator.id in self.no_type_check_names:
                    return True
        return False

    def dump_class(self, node, outer=None, local=False, holder=None):
        fields = []
        # The name of a class carries the name of the definition that
        # holds it: the class "Inner" that the body of "make" declares
        # is the class "make.Inner" of the project.
        name = node.name if outer is None else outer + "." + node.name
        # A data class holds the attributes of its instances, and the
        # decorator of the standard library builds the constructor that
        # takes them.
        data_class = self.is_data_class(node)
        # A typed dictionary declares the keys of a dictionary: its fields
        # are the attributes of the instances of the class, and the class
        # it builds is a dictionary. It has no constructor of its own.
        typed_dict = self.is_typed_dict(node)
        instance_fields = []
        for statement in self.class_body(node.body):
            if isinstance(statement, ast.Assign):
                for target in statement.targets:
                    if isinstance(target, ast.Name):
                        fields.append({
                            "name": target.id,
                            "static": True,
                            # The value is the only clue to the type of a
                            # class attribute that carries no annotation.
                            "declared": False,
                            "type": self.text_of(statement.value),
                            # The value may also say that the attribute holds
                            # an object of the standard library.
                            "builtin": infer_builtin(statement.value),
                            "line": statement.lineno,
                            "end": getattr(statement, "end_lineno", statement.lineno),
                        })
                        if target.id == "__slots__":
                            # The slots of a class are the attributes it
                            # holds: "__slots__ = ('int', 'is_safe')"
                            # declares the attributes "int" and "is_safe".
                            fields.extend(self.slots_of(statement.value, statement))
                    elif isinstance(target, ast.Tuple):
                        # The assignment binds several names at once:
                        # "S, T = ' \t'" declares the attributes "S" and "T".
                        for element in target.elts:
                            if isinstance(element, ast.Name):
                                fields.append({
                                    "name": element.id,
                                    "static": True,
                                    # The value of one name of the assignment
                                    # says nothing about the type of another.
                                    "type": None,
                                    "builtin": None,
                                    "line": statement.lineno,
                                    "end": getattr(statement, "end_lineno", statement.lineno),
                                })
            elif isinstance(statement, ast.AnnAssign):
                if isinstance(statement.target, ast.Name):
                    annotation = self.text_of(statement.annotation)
                    # The decorator of the standard library makes the
                    # annotated names the attributes of the instances of the
                    # class. A name that the annotation calls a class
                    # variable stays an attribute of the class itself.
                    class_variable = self.is_class_variable(annotation)
                    instance = (data_class or typed_dict) and not class_variable
                    attribute = {
                        "name": statement.target.id,
                        "static": not instance,
                        "declared": True,
                        "type": annotation,
                        "builtin": infer_builtin(statement.value),
                        "line": statement.lineno,
                        "end": getattr(statement, "end_lineno", statement.lineno),
                    }
                    fields.append(attribute)
                    if instance:
                        instance_fields.append(attribute)
            elif isinstance(statement, ast.AugAssign):
                if isinstance(statement.target, ast.Name):
                    # An augmented assignment adds to the value of a
                    # class attribute: "counter += 1" is an attribute of
                    # the class all the same.
                    fields.append({
                        "name": statement.target.id,
                        "static": True,
                        "declared": False,
                        "type": None,
                        "builtin": None,
                        "line": statement.lineno,
                        "end": getattr(statement, "end_lineno", statement.lineno),
                    })
            elif isinstance(statement, TYPE_ALIAS):
                # A type alias that a class body declares is an attribute
                # of the class: "type TA1[B] = dict[A, B]" declares the
                # attribute "TA1" of the class that declares it.
                alias = statement.name
                if isinstance(alias, ast.Name):
                    fields.append({
                        "name": alias.id,
                        "static": True,
                        "declared": False,
                        "type": None,
                        "builtin": None,
                        "line": statement.lineno,
                        "end": getattr(statement, "end_lineno", statement.lineno),
                    })
            elif isinstance(statement, (ast.Import, ast.ImportFrom)):
                # An import in the body of a class binds a name in the
                # class: "from email.iterators import walk" makes the
                # class hold the name "walk", and the call of it reaches
                # the member of the module the import names.
                for imported in imported_names(statement):
                    fields.append({
                        "name": imported,
                        "static": True,
                        "declared": False,
                        "type": None,
                        "builtin": None,
                        "line": statement.lineno,
                        "end": getattr(statement, "end_lineno", statement.lineno),
                    })

        methods = []
        literals = self.class_literals_of(node)
        for statement in self.class_body(node.body):
            if isinstance(statement, (ast.FunctionDef, ast.AsyncFunctionDef)):
                method, nested = self.dump_callable(statement, static=False,
                                            literals=literals,
                                            class_name=node.name,
                                            owner=name)
                # The attributes that the methods write on the receiver are
                # the instance attributes of the class.
                for attribute in method.pop("selfFields"):
                    fields.append(attribute)
                methods.append(method)
                # A definition that the body of the method declares is a
                # member of the class as well: the name of that member
                # carries the name of the method that holds it.
                for member in nested:
                    for attribute in member.pop("selfFields"):
                        fields.append(attribute)
                    methods.append(member)

        if data_class and self.generates_constructor(node):
            # The decorator builds the constructor that takes the fields of
            # the class, and the model holds it as a member of its own.
            methods.append(self.generated_constructor(node, instance_fields))

        bases = []
        tuple_fields = []
        for base in node.bases:
            names = self.named_tuple_fields(base)
            if names is None and isinstance(base, ast.Name):
                # The base may be a name that the module binds to a class
                # that the factory of the standard library builds.
                names = self.tuple_aliases.get(base.id)
            if names is None and self.is_named_tuple_base(base):
                # The class derives from the named tuple of typing: the
                # class it builds derives from "tuple" and holds the
                # attributes that the body of the class declares.
                bases.append("tuple")
                continue
            if names is None and self.is_typed_dict_base(base):
                # The class derives from the typed dictionary of typing:
                # the class it builds is a dictionary, and the dictionary
                # is a class of the language.
                bases.append("dict")
                continue
            if names is None:
                bases.append(self.base_name(base))
                continue
            # The base is a class that the factory of the standard library
            # builds: it derives from "tuple" and holds the attributes
            # that the factory names.
            bases.append("tuple")
            tuple_fields.extend(names)

        for field_name in tuple_fields:
            # The attributes that the factory names are the attributes of
            # the instances of the class, and the class holds them all the
            # same.
            fields.append({
                "name": field_name,
                "static": False,
                "type": None,
                "builtin": None,
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })

        # The classes that the body of the class declares are classes of
        # the project as well, and the name of such a class carries the name
        # of the class that declares it.
        nested = [statement for statement in self.class_body(node.body)
                  if isinstance(statement, ast.ClassDef)]

        definition = {
            "name": name,
            # A class that a body declares is a type of the project, and
            # the name of it carries the name of the member that holds it.
            # The frontend has to know that: the name of such a class is
            # not the name of a class of the module.
            "local": local,
            # The member that holds the class, when a member holds it.
            "holder": holder,
            # An enum of the standard library gets the attributes of an enum
            # from the machinery of the module, and the frontend has to know
            # that to read them.
            "enum": self.is_enum_class(node),
            # A data class and a typed dictionary get their attributes from
            # the machinery of the standard library, and the frontend has
            # to know it to read them.
            "dataClass": data_class,
            "typedDict": typed_dict,
            # The machinery of a data class writes the names of the fields
            # that the pattern matching of the language uses on the class,
            # unless it is told not to.
            "matchArgs": data_class and not self.disables_match_args(node),
            # The decorator of typing writes its marker on the class it
            # decorates.
            "noTypeCheck": self.is_no_type_check(node),
            "bases": bases,
            "metaclass": self.metaclass_name(node),
            # The calls that the decorators of the class are. A decorator
            # may copy the members of a class onto the class it decorates,
            # and the frontend has to know it to find the members behind
            # the names the bodies call.
            "decorators": self.decorator_calls(node),
            "line": node.lineno,
            "end": getattr(node, "end_lineno", node.lineno),
            "fields": fields,
            "methods": methods,
        }
        self.classes.append(definition)
        for child in nested:
            # A class that the body of a class declares is held by
            # the class that holds it: the body of that class is
            # where its own names are bound.
            self.dump_class(child, name, local=local,
                            holder=name if local else None)
        return definition

    def decorator_calls(self, node):
        """The calls that the decorators of the class are.

        A decorator may be a call: "add_configure_tests(StandardOptionsTests)"
        names the class whose members the decorator copies onto the class it
        decorates. The facts hold the name of the function and the text of
        every argument.
        """
        out = []
        for decorator in getattr(node, "decorator_list", []):
            if not isinstance(decorator, ast.Call):
                continue
            name = self.base_name(decorator.func)
            if not name:
                continue
            out.append({
                "name": name,
                "arguments": [self.text_of(argument)
                              for argument in decorator.args],
            })
        return out

    def copies_members(self, node):
        """The parameter whose members the function copies onto the object it is given.

        A decorator may copy the members of a class onto the class it
        decorates: "for name, func in vars(base).items(): setattr(cls, name,
        func)" writes the members of the class the parameter names onto the
        class the decorator is given. The facts hold the place of the
        parameter the members come from, and the component is null when the
        function copies no member.
        """
        parameters = []
        arguments = node.args
        for argument in (list(getattr(arguments, "posonlyargs", []))
                         + list(arguments.args)):
            parameters.append(argument.arg)
        if arguments.vararg is not None:
            parameters.append(arguments.vararg.arg)
        for argument in arguments.kwonlyargs:
            parameters.append(argument.arg)
        if arguments.kwarg is not None:
            parameters.append(arguments.kwarg.arg)
        if not parameters:
            return None
        # The name of every parameter, and the place of the parameter it
        # stands for.
        origin = {}
        for index, name in enumerate(parameters):
            origin[name] = index
        # The names that the body binds from a parameter: a name that the
        # body takes from a parameter stands for that parameter as well.
        for child in ast.walk(node):
            if isinstance(child, ast.Assign):
                if not isinstance(child.value, ast.Name):
                    continue
                source = child.value.id
                if source not in origin:
                    continue
                for target in child.targets:
                    if isinstance(target, ast.Name):
                        origin[target.id] = origin[source]
            if isinstance(child, ast.For):
                if not isinstance(child.iter, ast.Name):
                    continue
                source = child.iter.id
                if source not in origin:
                    continue
                targets = child.target.elts \
                    if isinstance(child.target, ast.Tuple) else [child.target]
                for target in targets:
                    if isinstance(target, ast.Name):
                        origin[target.id] = origin[source]
        # The names that the body writes an attribute on. The name is a
        # parameter of the function or of a function that stands in it: the
        # decorator is given the object it writes on.
        given = set(parameters)
        for child in ast.walk(node):
            if not isinstance(child, (ast.FunctionDef, ast.AsyncFunctionDef)):
                continue
            inner = child.args
            for argument in (list(getattr(inner, "posonlyargs", []))
                             + list(inner.args)):
                given.add(argument.arg)
            if inner.vararg is not None:
                given.add(inner.vararg.arg)
            for argument in inner.kwonlyargs:
                given.add(argument.arg)
            if inner.kwarg is not None:
                given.add(inner.kwarg.arg)
        # The names that the body writes. The body writes a name on an
        # object it is given: the decorator is given the class it writes
        # on.
        written = []
        for child in ast.walk(node):
            if not isinstance(child, ast.Call):
                continue
            function = child.func
            if not isinstance(function, ast.Name):
                continue
            if function.id not in ("setattr", "delattr"):
                continue
            if len(child.args) < 2:
                continue
            target = child.args[0]
            if not isinstance(target, ast.Name) or target.id not in given:
                continue
            written.append(self.text_of(child.args[1]))
        if not written:
            return None
        # The member that the body reads from a parameter and writes: the
        # body copies the member of the class the parameter names.
        for source, name in self.reads_of_members(node):
            if name not in written or source not in origin:
                continue
            return origin[source]
        # The name whose members the body enumerates.
        for child in ast.walk(node):
            source = self.enumerated_members(child)
            if source is None or source not in origin:
                continue
            return origin[source]
        return None

    def reads_of_members(self, node):
        """The members that the body reads, and the name they are read by.

        "getattr(source, name)" reads the member "name" of the object
        "source". The pairs are the name of the object and the name of the
        member.
        """
        out = []
        for child in ast.walk(node):
            if not isinstance(child, ast.Call):
                continue
            function = child.func
            if not isinstance(function, ast.Name) or function.id != "getattr":
                continue
            if len(child.args) < 2:
                continue
            source = child.args[0]
            if not isinstance(source, ast.Name):
                continue
            out.append((source.id, self.text_of(child.args[1])))
        return out

    def enumerated_members(self, node):
        """The name whose members the expression enumerates.

        "vars(base)" and "base.__dict__" are the members of the class the
        name stands for. The name is null when the expression enumerates
        nothing of that kind.
        """
        if isinstance(node, ast.Call):
            function = node.func
            if isinstance(function, ast.Name) and function.id == "vars" \
                    and len(node.args) == 1:
                argument = node.args[0]
                if isinstance(argument, ast.Name):
                    return argument.id
        if isinstance(node, ast.Attribute) and node.attr == "__dict__":
            if isinstance(node.value, ast.Name):
                return node.value.id
        return None

    def creates_attributes(self, node):
        """Whether the body creates attributes whose names it does not write.

        A decorator may give the object attributes at run time:
        "setattr(self, name, value)" writes an attribute whose name the
        source computes. The model holds no field for such an attribute,
        and its absence is not a gap in the model.
        """
        for child in ast.walk(node):
            if not isinstance(child, ast.Call):
                continue
            function = child.func
            if not isinstance(function, ast.Name):
                continue
            if function.id not in ("setattr", "delattr"):
                continue
            if len(child.args) < 2:
                continue
            name = child.args[1]
            if isinstance(name, ast.Constant) and isinstance(name.value, str):
                # The name is written down, and the model holds it.
                continue
            return True
        return False

    def metaclass_name(self, node):
        """The name of the metaclass of a class, as it was written.

        A class may name the metaclass that builds it: "class Foo(Base,
        metaclass=Meta):". The metaclass is a base of the class in the
        type system of Python, and the attributes that the methods of the
        metaclass write on the class belong to the class.
        """
        for keyword in node.keywords:
            if keyword.arg == "metaclass":
                return self.base_name(keyword.value)
        return None

    def base_name(self, node):
        if isinstance(node, ast.Name):
            return node.id
        if isinstance(node, ast.Attribute):
            # The module a base class comes from is part of its name:
            # "abc.ABC" is the "ABC" of the module "abc". The frontend
            # needs the module to tell a base class of the project from a
            # base class of another module, so the name keeps it.
            dotted = self.dotted_name(node)
            if dotted is not None:
                return dotted
        try:
            return ast.unparse(node)
        except Exception:
            return ""

    def dotted_name(self, node):
        """The name of an attribute with the names in front of it.

        The name is None when the attribute is not a plain path of names,
        as the one of "type(typing.Protocol)" is not.
        """
        return dotted_name_of(node)

    # ---- callables -----------------------------------------------------

    def bound_names(self, collector):
        """The names that the body of a callable binds.

        The parameters of the body are names of it, and so are the names
        that it writes to and the names that the definitions it declares
        bind. A body that closes over them reads them and does not read
        the module.
        """
        names = set(collector.parameter_names)
        for variable in collector.variables:
            names.add(variable["name"])
        return names

    def return_value_of(self, node):
        """The value that the body of a member returns.

        The body may return several values, and the model may use only
        the one that they all agree on: two values that say nothing about
        the same type say nothing about a type.
        """
        found = None
        for statement in self.return_statements(node.body):
            value = statement.value
            if value is None:
                # "return" without a value returns nothing.
                return None
            text = self.text_of(value)
            if text is None:
                return None
            if found is None:
                found = text
            elif found != text:
                # The values of the body disagree, and the model cannot
                # tell which one the call returns.
                return None
        return found

    def return_statements(self, body):
        """The return statements of a body, the scopes within it left out.

        A nested definition is a scope of its own: the statements of its
        body are not the statements of the body around it.
        """
        found = []

        def walk(statements):
            for statement in statements:
                if isinstance(statement, (ast.FunctionDef, ast.AsyncFunctionDef,
                                          ast.ClassDef)):
                    continue
                if isinstance(statement, ast.Return):
                    found.append(statement)
                    continue
                for child in ast.iter_child_nodes(statement):
                    if isinstance(child, ast.stmt):
                        walk([child])

        walk(body)
        return found

    def dump_callable(self, node, static, literals=None, class_name=None,
                      scope=None, hidden=frozenset(), prefix="", owner=""):
        """Dumps a callable of the module as a member.

        <p>A callable that a body declares is a member of its own: the
        name of that member carries the name of the member that holds
        it, so a definition of the body of "run" is the member
        "run.helper". The scope holds the names that the body that
        holds the definition binds: a nested function closes over them.
        The hidden names are the ones that the enclosing bodies bind,
        and a read of them is not a read of the module.

        :param node: the definition of the callable
        :param static: whether the callable is a static member
        :param literals: the literals that the class of the callable holds
        :param class_name: the class the callable belongs to
        :param scope: the variables of the body that holds the callable
        :param hidden: the names that the enclosing bodies bind
        :param prefix: the name of the member that holds the callable
        :param owner: the path of the class that owns the callable, empty
                      when the callable is a function of the module
        :return: the member, and the members that its body declares
        """
        collector = BodyCollector()
        # The class the callable belongs to: the receiver of the body is an
        # object of that class.
        collector.class_name = class_name
        # The annotations of the parameters say what the parameters hold,
        # and a guard of the body says what they hold after the guard.
        collector.parameter_types = self.parameter_types_of(node)
        # The literals that the class of the method holds. A loop of the
        # body may go over one of them, and the names it binds are then
        # the names the literal holds.
        collector.class_literals = literals or {}
        # The names of the parameters say which one of them the body gives
        # an attribute to.
        collector.parameter_names = [
            argument.arg
            for argument in list(getattr(node.args, "posonlyargs", []))
            + list(node.args.args)
        ]
        # The function may be the constructor of a class of the module.
        collector.is_constructor = node.name in self.constructors
        # The body of a definition closes over the names that the body that
        # holds it binds: a nested function reads the local variables of the
        # function it stands in.
        if scope:
            collector.variables.extend(scope)
        collector.collect(node)
        # The names the body reads that belong to the module. They are found
        # with the scope rules of the language and not with a scan of the
        # text: an attribute of the own type is not a read of a global, and
        # a name that a `global` declaration names is one.
        global_reads = ScopeCollector().free_names(node, hidden)

        decorators = []
        for decorator in getattr(node, "decorator_list", []):
            name = self.base_name(decorator)
            if name:
                decorators.append(name.split(".")[-1])

        receiver = self.receiver_of(node, decorators)
        parameters = []
        arguments = node.args
        positional = list(getattr(arguments, "posonlyargs", [])) + list(arguments.args)
        defaults = list(arguments.defaults)
        # The defaults stand for the last parameters of the signature: a
        # parameter that comes before them has no default of its own.
        offset = len(positional) - len(defaults)
        first = 0
        if receiver is not None and positional:
            # The receiver is not a parameter of the signature.
            first = 1
        for index in range(first, len(positional)):
            argument = positional[index]
            parameters.append({
                "name": argument.arg,
                "type": self.text_of(argument.annotation),
                # The default of a parameter says what the parameter holds
                # when the call site says nothing: "def f(base=TestCase)"
                # holds the class "TestCase" when the caller gives no base.
                "default": self.text_of(defaults[index - offset])
                          if index >= offset else None,
            })
        for index, argument in enumerate(arguments.kwonlyargs):
            parameters.append({
                "name": argument.arg,
                "type": self.text_of(argument.annotation),
                "default": self.text_of(arguments.kw_defaults[index])
                          if index < len(arguments.kw_defaults) else None,
            })
        if arguments.vararg is not None:
            parameters.append({
                "name": arguments.vararg.arg,
                "type": self.text_of(arguments.vararg.annotation),
                "varargs": True,
            })
        if arguments.kwarg is not None:
            parameters.append({
                "name": arguments.kwarg.arg,
                "type": self.text_of(arguments.kwarg.annotation),
                "kwargs": True,
            })

        name = prefix + node.name
        # The path of the member within the module: the name of the class
        # that owns it comes first, so the definition "helper" of the
        # body of "run" of the class "Order" is the member
        # "Order.run.helper". A class that the body declares carries the
        # path of the member that holds it.
        path = name if not owner else owner + "." + name
        member = {
            "name": name,
            # The path of the member within the module: the name of
            # the class that owns it comes first, so the definition
            # "helper" of the body of "run" of the class "Order" is
            # the member "Order.run.helper". The frontend looks a
            # class that a body declares up under the path of the
            # member that holds it.
            "path": path,
            "line": node.lineno,
            "end": getattr(node, "end_lineno", node.lineno),
            "async": isinstance(node, ast.AsyncFunctionDef),
            "static": static,
            "constructor": node.name == "__init__",
            "accessor": any(d in ACCESSOR_DECORATORS for d in decorators),
            "decorators": decorators,
            # The body may create attributes whose names it does not write
            # down, as a decorator does.
            "dynamicAttributes": self.creates_attributes(node),
            # The parameter whose members the function copies onto the
            # object it is given: a decorator may copy the members of a
            # class onto the class it decorates.
            "copiesMembers": self.copies_members(node),
            "receiver": receiver,
            "params": parameters,
            "returns": self.text_of(node.returns),
            # The value that the body returns says what the call returns:
            # a body that returns an object of a class returns an object
            # of that class.
            "returnsValue": self.return_value_of(node),
            "decisions": collector.decisions,
            "blocks": collector.blocks,
            "calls": collector.calls,
            "chains": collector.chains,
            "reads": collector.reads,
            "writes": collector.writes,
            "vars": collector.variables,
            "globalReads": sorted(global_reads),
            # The names that the body declares global, and the values it
            # gives them: they are values of the module.
            "globalWrites": collector.global_writes,
            "selfFields": collector.receiver_writes,
            # The parameters that the body gives an attribute to, and the
            # parameter that names the attribute.
            "givesAttributes": collector.given_attributes,
            # The imports of the body. They bind a name in the body of the
            # callable, and the frontend looks the name up there.
            "imports": collector.imports,
            # The lines of the definitions that the body declares: the lines
            # of a nested definition belong to the nested member and not to
            # the member that holds it, so every line is counted once.
            "nested": [],
        }

        nested_members = []
        for child in collector.definitions:
            if isinstance(child, ast.ClassDef):
                # A class that a body declares is a type of the project:
                # the name of the type carries the name of the member that
                # holds it, so the class "Inner" that the body of
                # "make" declares is the type "make.Inner".
                self.dump_class(child, outer=path, local=True, holder=path)
                # The lines of the class belong to the class and not to the
                # member that holds it: every line is counted once.
                member["nested"].append({
                    "line": child.lineno,
                    "end": getattr(child, "end_lineno", child.lineno),
                })
                continue
            if not isinstance(child, (ast.FunctionDef, ast.AsyncFunctionDef)):
                continue
            nested, deeper = self.dump_callable(
                child,
                static=static,
                literals=literals,
                class_name=class_name,
                scope=collector.variables,
                hidden=hidden | self.bound_names(collector),
                prefix=name + ".",
                owner=owner)
            member["nested"].append({
                "line": child.lineno,
                "end": getattr(child, "end_lineno", child.lineno),
            })
            nested_members.append(nested)
            nested_members.extend(deeper)
        return member, nested_members

    def receiver_of(self, node, decorators):
        """The name of the receiver of a method, or None for a plain function."""
        if "staticmethod" in decorators:
            return None
        arguments = node.args
        positional = list(getattr(arguments, "posonlyargs", [])) + list(arguments.args)
        if positional and positional[0].arg in ("self", "cls"):
            return positional[0].arg
        return None

    def parameter_types_of(self, node):
        """The annotations of the parameters of a callable."""
        types = {}
        arguments = node.args
        positional = list(getattr(arguments, "posonlyargs", [])) + list(arguments.args)
        for argument in positional:
            types[argument.arg] = self.text_of(argument.annotation)
        for argument in arguments.kwonlyargs:
            types[argument.arg] = self.text_of(argument.annotation)
        if arguments.vararg is not None:
            types[arguments.vararg.arg] = self.text_of(arguments.vararg.annotation)
        if arguments.kwarg is not None:
            types[arguments.kwarg.arg] = self.text_of(arguments.kwarg.annotation)
        return types

    def text_of(self, node):
        if node is None:
            return None
        try:
            text = ast.unparse(node)
        except Exception:
            return None
        return text if text else None

    def annotation_of(self, node):
        return self.text_of(getattr(node, "annotation", None))


class BodyCollector:
    """Collects the decisions, the blocks, the calls and the accesses."""

    def __init__(self):
        self.decisions = []
        self.blocks = []
        self.calls = []
        # The chains of calls: a call that is made on the result of another
        # call, as in "registry.next().read()".
        self.chains = []
        self.reads = []
        self.writes = []
        self.variables = []
        # The names that the body declares global: they are names of the
        # module, and the body binds them to the values it gives them.
        self.declared_globals = set()
        # The values that the body gives to the names of the module.
        self.global_writes = []
        # The definitions that the body declares: a function or a class of
        # its own. The body of a definition is a body of its own, and the
        # dump of the definition walks it.
        self.definitions = []
        # The attributes of the receiver that the body writes. They are the
        # instance attributes of the class.
        self.receiver_writes = []
        # The attributes that are the target of a call. They are already
        # recorded as a call, so they must not be recorded as a read too.
        self.call_targets = set()
        # The names that were already recorded as a variable.
        self.recorded_variables = set()
        # The attributes of the receiver that were already recorded as an
        # attribute of the class. The assignment that writes them and the
        # attribute itself must not record them twice.
        self.recorded_receiver_fields = set()
        # The attributes of the receiver that were written by their name at
        # run time. They are instance attributes of the class as well, and
        # each of them is recorded once.
        self.recorded_dynamic_fields = set()
        # The narrowings that the guards of the body say: a name and the
        # type that the guard gives it.
        self.narrowings = []
        # The types that the guards of a chain of "elif" exclude, by name.
        self.excluded = {}
        # The guards that say that an object has an attribute at run time.
        self.hasattr_guards = []
        # The class the body belongs to: the receiver of the body is an
        # object of that class.
        self.class_name = None
        # The types of the elements that the local variables hold, by name.
        self.local_elements = {}
        # The annotations of the parameters of the callable.
        self.parameter_types = {}
        # The types that the body gives the local variables.
        self.assigned_types = {}
        # The types that the values of the assignments name. A value
        # that builds an object says what it builds, and a guard that
        # says the opposite of what the body says tells the two of them
        # apart. The blocks are a stack: a block holds the assignments
        # of its own statements and not the ones of the code around it.
        self.assignment_scopes = [{}]
        # The names that a loop binds to a literal, and the literals.
        self.loop_literals = {}
        # The names of the locals that hold an instance of the class of the
        # callable.
        self.instance_locals = set()
        # The names of the parameters of the callable, in the order they
        # stand for.
        self.parameter_names = []
        # The parameters that the body gives an attribute to, and the
        # parameter that names the attribute.
        self.given_attributes = []
        # Whether the callable is the constructor of a class of the module.
        self.is_constructor = False
        # The literals that the class of the callable holds. A loop of the
        # body may go over one of them.
        self.class_literals = {}
        # The imports of the body. They bind a name in the body of the
        # callable, and the name may stand for a module or a class of the
        # project.
        self.imports = []

    def collect(self, function):
        # The names that a loop binds to a literal are known before the body
        # is walked: the attribute that the body writes by such a name may
        # be written before the loop that binds the name is reached.
        self.loop_literals = self.loop_literals_of(function.body)
        # The locals that hold an instance of the class are known before the
        # body is walked as well: the attribute that the body writes on
        # them may be written before the assignment that builds them.
        self.instance_locals = self.instance_locals_of(function)
        # The guards of the body do not reach beyond it.
        mark = len(self.hasattr_guards)
        self.walk_body(function.body)
        del self.hasattr_guards[mark:]

    def walk_body(self, statements, in_elif=False):
        """Walks the statements of a block.

        The narrowings that a guard of the block says do not reach beyond
        it: they are the truth of the block and not of the code around it.
        The types that the assignments of the block give to the names are
        the truth of the block as well, and they are returned.
        """
        mark = len(self.narrowings)
        scope = self.walk_scoped(statements, in_elif)
        del self.narrowings[mark:]
        return scope

    def walk_scoped(self, statements, in_elif=False):
        """Walks the statements of a block of their own.

        The types that the assignments of the block give to the names
        belong to the block and not to the code around it, and the block
        holds them.
        """
        scope = {}
        self.assignment_scopes.append(scope)
        self.walk_statements(statements, in_elif)
        self.assignment_scopes.pop()
        return scope

    def walk_statements(self, statements, in_elif=False):
        for statement in statements:
            self.walk(statement, in_elif)

    def parameters_of_lambda(self, node):
        """The names of the parameters of a lambda.

        <p>A lambda takes its parameters the way a function does, and it
        binds their names in its body. The body of the lambda is walked as
        the body of the member that holds it, and the frontend looks the
        names of the body up in the scope of that member.
        """
        arguments = node.args
        names = []
        for argument in list(getattr(arguments, "posonlyargs", [])) \
                + list(arguments.args) + list(arguments.kwonlyargs):
            names.append(argument.arg)
        if arguments.vararg is not None:
            names.append(arguments.vararg.arg)
        if arguments.kwarg is not None:
            names.append(arguments.kwarg.arg)
        return names

    def walk(self, node, in_elif=False):
        if node is None:
            return

        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            # A nested definition is a callable of its own; its body does not
            # belong to the flow of the enclosing function.
            # Its name is bound in the body that holds it all the same:
            # "def helper(): ..." binds the name "helper" in the body, and
            # "class Inner: ..." binds the name "Inner" there. The frontend
            # has to know that: a name that is not a local variable is
            # looked up among the classes of the project, and a class of the
            # project that carries the same simple name is a different
            # class.
            self.variables.append({
                "name": node.name,
                # A class that a body declares is a type of the project,
                # and the name of it stands for that type.
                "type": node.name if isinstance(node, ast.ClassDef) else None,
                "value": None,
                "line": node.lineno,
            })
            # The definition is a member of its own: the body of it is
            # walked by the dump of the definition, and the member that
            # holds it dumps it.
            self.definitions.append(node)
            return

        if isinstance(node, (ast.Import, ast.ImportFrom)):
            # An import of the body binds a name in the body: "from . import
            # Image" binds the name "Image" to the module of the package
            # that carries that name.
            self.imports.extend(import_records(node))
            return

        if isinstance(node, ast.If):
            self.decisions.append({"kind": "if", "line": node.lineno})
            if not in_elif:
                self.blocks.append({
                    "kind": "if",
                    "line": node.lineno,
                    "end": getattr(node, "end_lineno", node.lineno),
                })
            # The condition reads the state it guards. A read that only
            # happens in the condition is a read all the same.
            self.walk(node.test)
            self.walk_branches(node, in_elif)
            return

        if isinstance(node, (ast.For, ast.AsyncFor)):
            self.decisions.append({"kind": "for", "line": node.lineno})
            self.blocks.append({
                "kind": "for",
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
            self.walk(node.iter)
            # The loop binds the name of its target: "for item in items:"
            # binds the name "item" in the body of the member. The name is
            # a local variable, and the frontend has to know that: a name
            # that is not a local variable is looked up among the classes
            # of the project, and a class of the project that carries the
            # same simple name is a different class.
            self.walk(node.target)
            target = node.target
            iterated = self.text_of(node.iter)
            if isinstance(target, ast.Name) and iterated \
                    and iterated.isidentifier():
                # The name of the target holds what the loop goes over:
                # "for item in items:" binds "item" to an element of
                # "items". The frontend has to know what the name stands
                # for, because a name that is not a local variable is
                # looked up among the classes of the project, and a class
                # of the project that carries the same simple name is a
                # different class.
                self.variables.append({
                    "name": target.id,
                    "type": None,
                    "value": iterated,
                    "line": node.lineno,
                })
            for statement in node.body:
                self.walk(statement)
            for statement in node.orelse:
                self.walk(statement)
            return

        if isinstance(node, ast.While):
            self.decisions.append({"kind": "while", "line": node.lineno})
            self.blocks.append({
                "kind": "while",
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
            # The condition reads the state it guards.
            self.walk(node.test)
            for statement in node.body:
                self.walk(statement)
            for statement in node.orelse:
                self.walk(statement)
            return

        if isinstance(node, (ast.With, ast.AsyncWith)):
            # A "with" opens a block of its own: the body of it runs under
            # the guard of the context manager, and it is a level of
            # nesting all the same.
            self.blocks.append({
                "kind": "with",
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
            for item in node.items:
                self.walk(item.context_expr)
                if item.optional_vars is not None:
                    self.walk(item.optional_vars)
            for statement in node.body:
                self.walk(statement)
            return

        if isinstance(node, (ast.Try, ast.TryStar)):
            self.blocks.append({
                "kind": "try",
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
            for statement in node.body:
                self.walk(statement)
            for handler in node.handlers:
                # An except clause is an alternative to the body of the try,
                # not something nested inside it.
                self.decisions.append({"kind": "except", "line": handler.lineno})
                if handler.name:
                    # The name of the clause holds the exception that was
                    # caught: "except ValueError as error" binds the name
                    # "error" to an exception of that type.
                    self.variables.append({
                        "name": handler.name,
                        "type": self.text_of(handler.type),
                        "value": None,
                        "builtin": None,
                        "line": handler.lineno,
                    })
                for statement in handler.body:
                    self.walk(statement)
            for statement in node.orelse:
                self.walk(statement)
            for statement in node.finalbody:
                self.walk(statement)
            return

        if isinstance(node, ast.Match):
            self.blocks.append({
                "kind": "match",
                "line": node.lineno,
                "end": getattr(node, "end_lineno", node.lineno),
            })
            # The subject and the patterns read the state they match on.
            self.walk(node.subject)
            for case in node.cases:
                self.decisions.append({"kind": "case", "line": self.line_of_case(case)})
                # A guard reads the state it narrows the case down with.
                if case.guard is not None:
                    self.walk(case.guard)
                for statement in case.body:
                    self.walk(statement)
            return

        if isinstance(node, ast.Await):
            # An "await" is a decision point: the flow of the body waits
            # there, and the way out of it depends on what it waits for.
            self.decisions.append({"kind": "await", "line": node.lineno})
            self.walk(node.value)
            return

        if isinstance(node, ast.IfExp):
            self.decisions.append({"kind": "ternary", "line": node.lineno})
            self.walk(node.test)
            self.walk(node.body)
            self.walk(node.orelse)
            return

        if isinstance(node, ast.BoolOp):
            # "a and b and c" holds two short circuit operators, exactly like
            # the "&&" of the other languages.
            self.decisions.append({
                "kind": "short_circuit",
                "line": node.lineno,
                "count": max(0, len(node.values) - 1),
            })
            for value in node.values:
                self.walk(value)
            return

        if isinstance(node, (ast.ListComp, ast.SetComp, ast.DictComp, ast.GeneratorExp)):
            # The conditions of a comprehension live on its generators, not
            # on the comprehension node itself: a list comprehension has the
            # fields "elt" and "generators" only.
            for generator in node.generators:
                self.walk(generator.iter)
                # The generator binds the name of its target: "[item for
                # item in items]" binds the name "item" in the
                # comprehension. The name is a local variable of the member
                # that holds the comprehension, and the frontend has to
                # know that.
                self.walk(generator.target)
                for condition in generator.ifs:
                    self.decisions.append({
                        "kind": "comprehension_if",
                        "line": condition.lineno,
                    })
                    self.walk(condition)
            if isinstance(node, ast.DictComp):
                self.walk(node.key)
                self.walk(node.value)
            else:
                self.walk(node.elt)
            return

        if isinstance(node, ast.Lambda):
            # A lambda is a callable of its own: the body of it does not
            # belong to the flow of the enclosing member. The decisions
            # and the blocks of the body do not add to the complexity and
            # to the nesting of the member that holds it, and the calls
            # and the accesses of the body are still recorded.
            decisions = len(self.decisions)
            blocks = len(self.blocks)
            for default in node.args.defaults:
                self.walk(default)
            for default in node.args.kw_defaults:
                if default is not None:
                    self.walk(default)
            # The parameters of the lambda are the names its body binds:
            # "lambda item: item.name" binds the name "item". The body is
            # walked as the body of the member that holds the lambda, and
            # the name has to be in the scope of that member.
            for name in self.parameters_of_lambda(node):
                self.variables.append({
                    "name": name,
                    "type": None,
                    "value": None,
                    "line": node.lineno,
                })
            self.walk(node.body)
            del self.decisions[decisions:]
            del self.blocks[blocks:]
            return

        if isinstance(node, ast.Subscript):
            self.record_subscript(node)
            return

        if isinstance(node, ast.Call):
            self.record_call(node)
            self.generic_children(node)
            return

        if isinstance(node, ast.Attribute):
            self.record_attribute(node)
            self.generic_children(node)
            return

        if isinstance(node, ast.Name):
            if isinstance(node.ctx, ast.Store) and id(node) not in self.recorded_variables:
                self.variables.append({
                    "name": node.id,
                    "type": None,
                    "value": None,
                    "line": node.lineno,
                })
            self.generic_children(node)
            return

        if isinstance(node, ast.Global):
            # The name is a name of the module even where the body writes to
            # it: "global ET" makes the name "ET" a name of the module.
            self.declared_globals.update(node.names)
            return

        if isinstance(node, ast.Assign):
            # A plain assignment. The value is kept as it was written, because
            # it is often the only clue to the type of the variable.
            for target in node.targets:
                if isinstance(target, ast.Name):
                    self.recorded_variables.add(id(target))
                    self.variables.append({
                        "name": target.id,
                        "type": None,
                        "value": self.text_of(node.value),
                        # The value may also say that the variable holds an
                        # object of the standard library.
                        "builtin": infer_builtin(node.value),
                        # The value may build an object of a class of the
                        # project: "policy = DefaultCookiePolicy()" builds a
                        # policy of the class "DefaultCookiePolicy".
                        "constructed": self.constructed_of(node.value),
                        # The value may name a module, as "import_fresh_module
                        # ('xml.etree.ElementTree')" does.
                        "module": module_of_call(node.value),
                        "line": node.lineno,
                    })
                    if target.id in self.declared_globals:
                        # The body writes to a name of the module, and the
                        # module binds the name to the value.
                        self.global_writes.append({
                            "name": target.id,
                            "value": self.text_of(node.value),
                            "module": module_of_call(node.value),
                            "line": node.lineno,
                        })
                    value_type = self.type_text_of_value(node.value)
                    if value_type is not None:
                        self.assignment_scopes[-1][target.id] = value_type
                    # The elements of a list or a tuple are written down,
                    # and the name that takes one of them out of the
                    # container holds that element.
                    self.record_elements(target.id, node.value)
                elif isinstance(target, ast.Tuple):
                    # The assignment binds several names at once: "te, e =
                    # queue.pop()" binds the name "te" to the first element
                    # of the tuple and the name "e" to the second one.
                    types = self.element_types(node.value)
                    for index, element in enumerate(target.elts):
                        if not isinstance(element, ast.Name):
                            continue
                        self.variables.append({
                            "name": element.id,
                            "type": types[index] if index < len(types) else None,
                            "value": None,
                            "builtin": None,
                            "line": node.lineno,
                        })
                elif self.is_receiver_attribute(target) \
                        and id(target) not in self.recorded_receiver_fields:
                    # The attribute of the receiver that the body writes is
                    # an attribute of the class. The value of the assignment
                    # is the only clue to its type.
                    self.recorded_receiver_fields.add(id(target))
                    self.receiver_writes.append({
                        "name": target.attr,
                        "static": False,
                        "declared": False,
                        "type": self.receiver_write_type(node.value),
                        "builtin": infer_builtin(node.value),
                        # The names that the value may be one of: the
                        # parameter that the constructor gives the
                        # attribute is one of them, and a value that
                        # names no parameter is something else.
                        "values": self.names_of(node.value),
                        # A guard that says what the value is says it
                        # here as well: the attribute holds what the
                        # value holds. Only a value that is a name says
                        # that: the value "version._epoch" is an
                        # attribute of the version and not the version.
                        "narrowed": self.narrowed_value(node.value),
                        "line": target.lineno,
                    })
            self.generic_children(node)
            return

        if isinstance(node, ast.AnnAssign):
            if isinstance(node.target, ast.Name):
                self.recorded_variables.add(id(node.target))
                # The annotation of the variable says what it holds, and a
                # guard of the body says what it holds after the guard.
                self.assigned_types.setdefault(node.target.id,
                                               self.text_of(node.annotation))
                annotation = self.text_of(node.annotation)
                if annotation:
                    self.assignment_scopes[-1][node.target.id] = annotation
                self.variables.append({
                    "name": node.target.id,
                    "type": self.text_of(node.annotation),
                    "value": self.text_of(node.value),
                    "builtin": infer_builtin(node.value),
                    "constructed": self.constructed_of(node.value),
                    # The value may name a module, as "import_fresh_module
                    # ('xml.etree.ElementTree')" does.
                    "module": module_of_call(node.value),
                    "line": node.lineno,
                })
                if node.target.id in self.declared_globals:
                    # The body writes to a name of the module, and the module
                    # binds the name to the value.
                    self.global_writes.append({
                        "name": node.target.id,
                        "value": self.text_of(node.value),
                        "module": module_of_call(node.value),
                        "line": node.lineno,
                    })
                self.generic_children(node)
                return
            if isinstance(node.target, ast.Attribute):
                # A typed attribute of the receiver: "self.x: Product = ...".
                if isinstance(node.target.value, ast.Name) \
                        and node.target.value.id in ("self", "cls"):
                    self.receiver_writes.append({
                        "name": node.target.attr,
                        "static": False,
                        "declared": True,
                        "type": self.text_of(node.annotation),
                        # The names that the value may be one of: the
                        # parameter that the constructor gives the
                        # attribute is one of them, and a value that
                        # names no parameter is something else.
                        "values": self.names_of(node.value),
                        "line": node.lineno,
                    })
                    self.walk(node.value)
                    return
            self.generic_children(node)
            return

        self.generic_children(node)

    def walk_branches(self, node, in_elif):
        """Walks the two branches of an "if" and narrows what they say.

        A guard may say what the object it tests is: "isinstance(order,
        Order)" says that the order is an order, and the body of the "if"
        may read the attributes of an order. A guard that says the
        opposite - "not isinstance(order, Order)" - says the same about
        the "else" branch, and about the code that follows the "if" when
        the body of the "if" leaves the function.
        """
        guard = self.guard_of(node.test)
        if guard is None:
            self.walk_guarded(node, in_elif)
            return
        name = guard["name"]
        narrowed = guard["type"]
        if guard["negated"]:
            # The body of the "if" runs when the object is not of the
            # narrowed type, and the "else" runs when it is.
            body_scope = self.walk_body(node.body)
            else_scope = self.narrowed_statements(node.orelse, name,
                                                 narrowed, True)
            if self.exits(node.body):
                # The body leaves the function, so the code that follows
                # the "if" is reached only when the object is of the
                # narrowed type.
                self.narrowings.append({"name": name, "type": narrowed})
            elif body_scope.get(name) == narrowed \
                    and else_scope.get(name) in (None, narrowed):
                # The body gives the name a value of the narrowed type,
                # and the "else" gives it the narrowed type: the code
                # that follows the "if" sees the name of that type.
                self.narrowings.append({"name": name, "type": narrowed})
            return
        # The body of the "if" runs when the object is of the narrowed
        # type, and the "else" runs when it is not.
        self.narrowed_statements(node.body, name, narrowed, in_elif)
        self.exclude(name, narrowed)
        try:
            if len(node.orelse) == 1 and isinstance(node.orelse[0], ast.If):
                # An "elif" is a guard of its own, and it excludes what
                # the "if" before it excluded.
                self.walk(node.orelse[0], True)
            else:
                complement = self.complement_of(name)
                if complement is None:
                    self.walk_scoped(node.orelse, True)
                else:
                    self.narrowed_statements(node.orelse, name, complement, True)
        finally:
            self.unexclude(name, narrowed)

    def walk_guarded(self, node, in_elif):
        """Walks the branches of an "if" that says what an object has.

        A guard of the builtin hasattr says that the object has the
        attribute at run time. The model holds no field for an attribute
        that the source creates at run time, and its absence is not a gap
        in the model.
        """
        attribute = self.hasattr_of(node.test)
        if attribute is None:
            self.walk_body(node.body)
            # The "orelse" of an if is an elif when it is another if, and
            # a plain else otherwise. An elif is a decision but not a
            # deeper level.
            self.walk_scoped(node.orelse, True)
            return
        mark = len(self.hasattr_guards)
        self.hasattr_guards.append(attribute)
        if attribute["negated"]:
            # The body runs when the object does not have the attribute,
            # and the "else" runs when it has it.
            written = len(self.writes)
            self.walk_body(node.body)
            made = self.creates_attribute(attribute, written)
            del self.hasattr_guards[mark:]
            self.hasattr_guards.append(attribute)
            self.walk_scoped(node.orelse, True)
            del self.hasattr_guards[mark:]
            if made:
                # The body gave the object the attribute, so the code that
                # follows the "if" finds it there. The attribute is one
                # that the source creates at run time, and the model holds
                # no field for it: its absence is not a gap in the model.
                self.hasattr_guards.append({"name": attribute["name"],
                                            "attribute": attribute["attribute"],
                                            "negated": False})
            return
        self.walk_body(node.body)
        del self.hasattr_guards[mark:]
        self.walk_scoped(node.orelse, True)

    def creates_attribute(self, attribute, written):
        """Whether the statements of a block gave the object the attribute.

        A guard of the builtin hasattr that says the opposite - "not
        hasattr(order, 'total')" - is often the way an attribute comes
        into being: the body of the guard writes it, and the code that
        follows the guard finds it there.
        """
        for write in self.writes[written:]:
            if write.get("name") == attribute["attribute"] \
                    and write.get("owner") == attribute["name"]:
                return True
        return False

    def record_elements(self, name, value):
        """Records the types of the elements that a container holds.

        A list or a tuple holds elements, and the elements of a literal are
        written down: "queue = [(self, exc_value)]" holds a tuple of the
        receiver and of the exception. The name that takes one of them out
        of the container holds that element.
        """
        if not isinstance(value, (ast.List, ast.Tuple)):
            return
        types = self.types_of_elements(value.elts)
        if types:
            self.local_elements[name] = types

    def element_types(self, value):
        """The types of the elements that a value holds, as far as known."""
        if isinstance(value, ast.Name):
            return self.local_elements.get(value.id, [])
        if isinstance(value, ast.Call):
            function = value.func
            if isinstance(function, ast.Attribute) \
                    and function.attr in ("pop", "popitem") \
                    and isinstance(function.value, ast.Name):
                return self.local_elements.get(function.value.id, [])
            return []
        if isinstance(value, (ast.List, ast.Tuple)):
            return self.types_of_elements(value.elts)
        return []

    def types_of_elements(self, elements):
        """The types of the elements of a literal, as far as they are known."""
        if len(elements) == 1 and isinstance(elements[0], ast.Tuple):
            # The literal holds a tuple, and the elements of the tuple are
            # the ones that the name holds when it takes one of them out.
            return self.types_of_elements(elements[0].elts)
        return [self.type_of_expression(element) for element in elements]

    def type_of_expression(self, node):
        """The type that an expression names, when it names one."""
        if isinstance(node, ast.Name):
            if node.id == "self":
                return self.class_name
            return self.type_of_name(node.id)
        if isinstance(node, ast.Call):
            function = node.func
            if isinstance(function, ast.Name):
                return function.id
            if isinstance(function, ast.Attribute):
                return dotted_name_of(function)
        return None

    def type_of_name(self, name):
        """The type that a name holds, when the source says what it holds."""
        declared = self.parameter_types.get(name)
        if declared:
            return declared
        for variable in reversed(self.variables):
            if variable["name"] == name and variable.get("type"):
                return variable["type"]
        return None

    def receiver_write_type(self, value):
        """The type that a value gives to the attribute it is written to.

        A value that names a class gives an object of that class: "self.x =
        Order()" gives an order. A choice of values gives what one of them
        gives: "self.policy = policy or DefaultCookiePolicy()" gives a
        policy of the default kind.
        """
        if isinstance(value, ast.BoolOp):
            for element in value.values:
                found = self.receiver_write_type(element)
                if found is not None:
                    return found
            return None
        return self.type_text_of_value(value)

    def narrowed_statements(self, statements, name, narrowed, in_elif=False):
        """Walks the statements of a block with a narrowing in force.

        The types that the assignments of the block give to the names are
        the truth of the block, and the block holds them.
        """
        mark = len(self.narrowings)
        self.narrowings.append({"name": name, "type": narrowed})
        scope = self.walk_scoped(statements, in_elif)
        del self.narrowings[mark:]
        return scope

    def guard_of(self, test):
        """The narrowing that the guard of an "if" says, or None.

        A guard is a call of the builtin isinstance: "isinstance(order,
        Order)" says that the order is an order, and the body of the "if"
        may read the attributes of an order. A guard that is negated says
        the opposite of what it tests.
        """
        negated = False
        node = test
        if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.Not):
            negated = True
            node = node.operand
        if not isinstance(node, ast.Call) \
                or not isinstance(node.func, ast.Name) \
                or node.func.id != "isinstance" \
                or len(node.args) != 2:
            return None
        target = node.args[0]
        if not isinstance(target, ast.Name):
            return None
        narrowed = self.types_of(node.args[1])
        if narrowed is None:
            return None
        return {"name": target.id, "type": narrowed, "negated": negated}

    def hasattr_of(self, test):
        """The attribute that a guard says the object has, or None.

        A guard of the builtin hasattr says that the object has the
        attribute at run time: "hasattr(order, 'total')" says that the
        order has the attribute "total", whatever the type of the order
        is.
        """
        negated = False
        node = test
        if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.Not):
            negated = True
            node = node.operand
        if not isinstance(node, ast.Call) \
                or not isinstance(node.func, ast.Name) \
                or node.func.id != "hasattr" \
                or len(node.args) != 2:
            return None
        target = node.args[0]
        if not isinstance(target, ast.Name):
            return None
        attribute = node.args[1]
        if not isinstance(attribute, ast.Constant) \
                or not isinstance(attribute.value, str):
            return None
        return {"name": target.id, "attribute": attribute.value,
                "negated": negated}

    def types_of(self, node):
        """The types that a guard names, as they were written.

        A guard may name several types at once: "isinstance(order,
        (Order, Invoice))" says that the order is one of the two. The
        types are written the way a union is written, and the frontend
        reads a union as it reads any other annotation.
        """
        if isinstance(node, ast.Tuple):
            parts = []
            for element in node.elts:
                text = self.text_of(element)
                if text is None:
                    return None
                parts.append(text)
            return " | ".join(parts) if parts else None
        return self.text_of(node)

    def exits(self, statements):
        """Whether the statements of a block always leave the function.

        A block that ends with a return, a raise, a continue or a break
        is not reached again: the code that follows it is reached only
        when the guard of the block said the opposite.
        """
        if not statements:
            return False
        last = statements[-1]
        if isinstance(last, (ast.Return, ast.Raise, ast.Continue, ast.Break)):
            return True
        if isinstance(last, ast.If):
            return self.exits(last.body) and self.exits(last.orelse)
        return False

    def exclude(self, name, narrowed):
        """Records that a guard says that the name is not of the type."""
        self.excluded.setdefault(name, []).append(narrowed)

    def unexclude(self, name, narrowed):
        """Forgets that a guard said that the name is not of the type."""
        excluded = self.excluded.get(name)
        if excluded:
            excluded.pop()

    def complement_of(self, name):
        """The type that is left when the guards of a chain exclude some.

        The source says what the variable holds, and the guards of the
        chain say what it is not: the type that is left is the one the
        "else" branch of the chain works with.
        """
        declared = self.declared_type(name)
        if not declared:
            return None
        excluded = set(self.excluded.get(name, []))
        if not excluded:
            return None
        branches = [branch.strip() for branch in declared.split("|")
                    if branch.strip()]
        remaining = [branch for branch in branches if branch not in excluded]
        if not remaining or len(remaining) == len(branches):
            return None
        return " | ".join(remaining)

    def declared_type(self, name):
        """The type that the source gives the variable, or None.

        The type comes from the annotation of the parameter or of the
        assignment. A value that the variable is given says nothing
        about the type: "build_order()" builds an order, and the name of
        the function is not the name of a type.
        """
        declared = self.assigned_types.get(name)
        if declared:
            return declared
        return self.parameter_types.get(name)

    def constructed_of(self, node):
        """The class that a value builds, when the value builds one.

        A name that is called builds an object: "policy =
        DefaultCookiePolicy()" builds a policy of the class
        "DefaultCookiePolicy". The name may be the name of a function all
        the same, and the frontend looks the name up among the classes that
        the module reaches before it believes it.
        """
        if isinstance(node, ast.Call) and isinstance(node.func, ast.Name):
            return node.func.id
        return None

    def narrowed_value(self, node):
        """The type that a guard gives the value of an assignment.

        A guard says what the object it tests is, and the value of an
        assignment is that object when it is a name: "self.x = image" is
        an image that the guard says is a dib. A value that reads an
        attribute is that attribute and not the object it is read on.
        """
        if not isinstance(node, ast.Name):
            return None
        return self.narrowed_type(node.id)

    def type_text_of_value(self, node):
        """The type that a value names, when it names one.

        A value that builds an object says what it builds: "Dib(image)" is
        a dib, and the name of the class that is built is the type. A
        value that says nothing about a type names none.
        """
        if not isinstance(node, ast.Call):
            return None
        function = node.func
        if isinstance(function, ast.Name):
            return function.id
        if isinstance(function, ast.Attribute):
            return dotted_name_of(function)
        return None

    def narrowed_type(self, owner):
        """The type that a guard gives the owner of an access, or None.

        The guard says what the variable at the head of the owner is,
        and the access is made on that variable: "order.total" is read
        on the order that the guard narrowed.
        """
        if not owner:
            return None
        head = owner.split(".")[0]
        for narrowing in reversed(self.narrowings):
            if narrowing["name"] == head:
                return narrowing["type"]
        return None

    def hasattr_guard_of(self, owner, name):
        """The guard that says what the owner of an access has.

        The guard is the one that names the owner and the attribute, and
        the last one of them is the one that is in force.
        """
        if not owner or not name:
            return None
        head = owner.split(".")[0]
        for guard in reversed(self.hasattr_guards):
            if guard["name"] == head and guard["attribute"] == name:
                return guard
        return None

    def guarded_attribute(self, owner, name):
        """Whether a guard says that the owner has the attribute."""
        return self.hasattr_guard_of(owner, name) is not None

    def with_guard(self, entry, owner, name, write=False):
        """Adds what the guards say about the owner of an access.

        The narrowed type is the type that the guard gives the owner, and
        the guard of the builtin hasattr says that the attribute is there
        at run time. A guard that says the opposite - "not hasattr(order,
        'total')" - says that the attribute is not there: the body of
        such a guard is the place where the attribute comes into being,
        and the write in it gives the attribute to the class of the
        object. A write in the body is therefore not a reach into data
        that the object holds at run time, and it is not marked as one.
        """
        narrowed = self.narrowed_type(owner)
        if narrowed is not None:
            entry["ownerType"] = narrowed
        guard = self.hasattr_guard_of(owner, name)
        if guard is not None and not (write and guard.get("negated")):
            entry["guarded"] = True
        return entry

    def line_of_case(self, case):
        """The line of a "case" of a match statement.

        A match case has no line of its own: the fields of the node are
        "pattern", "guard" and "body" only. The line comes from the
        pattern, and the body is the fallback.
        """
        pattern = getattr(case, "pattern", None)
        line = getattr(pattern, "lineno", None)
        if line is None and getattr(case, "body", None):
            line = getattr(case.body[0], "lineno", None)
        return line if line is not None else 1

    def generic_children(self, node):
        for child in ast.iter_child_nodes(node):
            self.walk(child)

    def record_call(self, node):
        function = node.func
        if isinstance(function, ast.Name):
            self.calls.append({
                "name": function.id,
                "owner": None,
                "line": node.lineno,
                "args": self.argument_count(node),
                # The arguments as they were written. The frontend reads the
                # type of an argument at the call site, and that is what
                # tells the type of the parameter the argument stands for.
                "arguments": self.arguments_of(node),
                # The names of the keyword arguments, and the names of the
                # dictionaries the call unpacks. A body that builds a class
                # gives it the attributes that the keyword arguments of its
                # call sites name, and the names are what tells it which
                # attributes those are.
                "keywords": keyword_names_of(node),
                "unpacked": unpacked_names_of(node),
            })
            # "setattr(order, 'total', 3)" writes an attribute that the
            # source never writes as an attribute.
            self.record_dynamic_attribute(node, function.id)
            # "setattr(cls, name, value)" gives an attribute to the class
            # the helper is handed.
            self.record_given_attribute(node, function.id)
            return
        if isinstance(function, ast.Attribute):
            owner = self.owner_of(function.value)
            entry = {
                "name": function.attr,
                "owner": owner,
                "line": node.lineno,
                "args": self.argument_count(node),
                "arguments": self.arguments_of(node),
                "keywords": keyword_names_of(node),
                "unpacked": unpacked_names_of(node),
            }
            if isinstance(function.value, ast.Subscript):
                # The call is made on an element of a container, as
                # "self['menu'].delete(0, 'end')" is. The member belongs to
                # the element and not to the class the subscript stands in.
                entry["subscript"] = True
            # The guard says what the object the call is made on is.
            self.with_guard(entry, owner, function.attr)
            self.calls.append(entry)
            # The attribute that holds the function is not a data access.
            self.call_targets.add(id(function))
            # A call that is made on the result of another call is a chain.
            chain = self.chain_of(node)
            if chain is not None:
                self.chains.append({"names": chain, "line": node.lineno})

    def chain_of(self, node):
        """The names of the calls that a call is made on, the receiver first.

        A chain is a call that is made on the result of another call, as in
        "registry.next().read()". The names come in the order the calls are
        written, and a chain of one call is no chain at all.
        """
        names = []
        current = node
        while isinstance(current, ast.Call) and isinstance(current.func, ast.Attribute):
            names.insert(0, current.func.attr)
            current = current.func.value
        return names if len(names) > 1 else None

    def is_super_call(self, node):
        """Whether an expression is a call of the builtin super."""
        return (isinstance(node, ast.Call)
                and isinstance(node.func, ast.Name)
                and node.func.id == "super")

    def loop_literals_of(self, statements):
        """The names that a loop binds to a literal, and the literals.

        A loop over a list of literals says what the name it binds stands
        for: "for name in ('spaces', 'tabs'):" binds the name "name" to
        "spaces" or to "tabs", and the source writes the names down. A
        loop over a list of pairs binds the name of the first element of
        every pair to the first element of the pair.

        The names are gathered before the body is walked: the attribute
        that the body writes by such a name may be written before the
        loop that binds the name is reached.
        """
        found = {}
        self.gather_loop_literals(statements, found)
        return found

    def gather_loop_literals(self, statements, found):
        for statement in statements:
            if isinstance(statement, (ast.FunctionDef, ast.AsyncFunctionDef,
                                      ast.ClassDef)):
                # A scope of its own: the loop inside it binds a name of
                # that scope and not of this one.
                continue
            if isinstance(statement, (ast.For, ast.AsyncFor)):
                for name, values in self.loop_binding(statement).items():
                    found.setdefault(name, set()).update(values)
            for child in ast.iter_child_nodes(statement):
                if isinstance(child, ast.stmt):
                    self.gather_loop_literals([child], found)

    def loop_binding(self, node):
        """The names that a loop binds, and the literals they stand for.

        The loop is over a list of literals: every literal of the list is a
        value of the name, and every first element of a pair of the list is
        a value of the name of the first element of the target.
        """
        values = node.iter
        if not isinstance(values, (ast.List, ast.Tuple, ast.Set)):
            values = self.literal_of_class_attribute(values)
            if values is None:
                return {}
        names = []
        if isinstance(node.target, ast.Name):
            names = [(node.target.id, 0)]
        elif isinstance(node.target, (ast.Tuple, ast.List)):
            for index, element in enumerate(node.target.elts):
                if isinstance(element, ast.Name):
                    names.append((element.id, index))
        found = {}
        for element in values.elts:
            if isinstance(element, ast.Constant) \
                    and isinstance(element.value, str):
                literals = [element.value]
            elif isinstance(element, (ast.Tuple, ast.List)):
                literals = [item.value for item in element.elts
                            if isinstance(item, ast.Constant)
                            and isinstance(item.value, str)]
            else:
                continue
            for name, index in names:
                if index < len(literals):
                    found.setdefault(name, set()).add(literals[index])
        return found

    def literal_of_class_attribute(self, node):
        """The literal that the class holds under the name of the attribute.

        A loop may go over a literal that the class holds:
        "for attr in self.ATTRS:" goes over the names of the attributes
        that the class gives to its instances. The source writes the names
        down in the literal, and the loop binds a name to every one of
        them.
        """
        if not isinstance(node, ast.Attribute):
            return None
        if not isinstance(node.value, ast.Name):
            return None
        if node.value.id not in ("self", "cls"):
            return None
        return self.class_literals.get(node.attr)

    def instance_locals_of(self, function):
        """The names of the locals that hold an instance of the class.

        A method may build the instance of the class and keep it in a
        local: "obj = super().__new__(cls)" builds an object of the class,
        and the attributes that the body writes on it are the instance
        attributes of the class. The method "__new__" builds the object
        that it hands back, and that object is an instance of the class.
        """
        found = set()
        statements = self.statements_of(function.body)
        for node in statements:
            if isinstance(node, ast.Assign) and self.builds_an_instance(node.value):
                for target in node.targets:
                    if isinstance(target, ast.Name):
                        found.add(target.id)
        if function.name == "__new__":
            # The object that the method hands back is an instance of the
            # class: that is what the method is for.
            for node in statements:
                if isinstance(node, ast.Return) and isinstance(node.value, ast.Name):
                    found.add(node.value.id)
        return found

    def statements_of(self, body):
        """The statements of a body, the ones of the scopes within it left out.

        A nested definition is a scope of its own: the statements of its
        body are not the statements of the body around it.
        """
        found = []

        def walk(statements):
            for statement in statements:
                if isinstance(statement, (ast.FunctionDef, ast.AsyncFunctionDef,
                                          ast.ClassDef)):
                    continue
                found.append(statement)
                for child in ast.iter_child_nodes(statement):
                    if isinstance(child, ast.stmt):
                        walk([child])

        walk(body)
        return found

    def builds_an_instance(self, value):
        """Whether a value builds an instance of the class of the method.

        "super().__new__(cls)" builds an object of the class of the
        method: the class is the one that the method belongs to, and the
        object is an instance of it.

        "object.__new__(cls)" builds an object of the class as well, when
        the function is the constructor of a class: the parameter that
        stands for the class says which one it is.
        """
        if not isinstance(value, ast.Call):
            return False
        function = value.func
        if not isinstance(function, ast.Attribute):
            return False
        if function.attr != "__new__":
            return False
        if self.is_super_call(function.value):
            return True
        if not self.is_constructor:
            return False
        if len(value.args) != 1:
            return False
        argument = value.args[0]
        if not isinstance(argument, ast.Name):
            return False
        if not self.parameter_names:
            return False
        return argument.id == self.parameter_names[0]

    def record_dynamic_attribute(self, node, builtin):
        """Records the attribute that a builtin writes or reads by its name.

        Python can write and read an attribute whose name the source spells
        out as a literal: "setattr(order, 'total', 3)" writes the attribute
        "total" of the object, and "getattr(order, 'total')" reads it. The
        name is written down, so the access is a fact and not a guess.

        A name that a loop binds to a literal says the same: the source
        writes the names down as well.

        A name that says nothing says nothing: the source does not tell
        which attribute is meant, and a guess would be worse than nothing.
        """
        if builtin not in DYNAMIC_ATTRIBUTE_BUILTINS or len(node.args) < 2:
            return
        names = self.attribute_names(node.args[1])
        if not names:
            return
        target = node.args[0]
        owner = self.owner_of(target)
        if owner is None:
            return
        for name in names:
            self.record_attribute_by_name(node, builtin, target, owner, name)

    def record_given_attribute(self, node, builtin):
        """Records that the body gives an attribute to one of its parameters.

        A helper may give an attribute to the class it is handed:
        "setattr(cls, name, value)" gives the attribute "name" to the
        class "cls". The names of the parameters say which one is the
        class and which one names the attribute.
        """
        if builtin != "setattr" or len(node.args) < 2:
            return
        target = node.args[0]
        name = node.args[1]
        if not isinstance(target, ast.Name) or not isinstance(name, ast.Name):
            return
        if target.id not in self.parameter_names:
            return
        if name.id not in self.parameter_names:
            return
        given = [self.parameter_names.index(target.id) + 1,
                 self.parameter_names.index(name.id) + 1]
        if given not in self.given_attributes:
            self.given_attributes.append(given)

    def attribute_names(self, attribute):
        """The names that the attribute of a builtin stands for.

        A literal names one attribute. A name that a loop binds to a
        literal names every one of them: "for name in ('spaces', 'tabs'):
        setattr(self, name, value)" writes the attribute "spaces" and the
        attribute "tabs", and the source writes the names down.
        """
        if isinstance(attribute, ast.Constant) \
                and isinstance(attribute.value, str):
            return [attribute.value]
        if isinstance(attribute, ast.Name):
            return sorted(self.loop_literals.get(attribute.id, ()))
        return []

    def record_attribute_by_name(self, node, builtin, target, owner, name):
        """Records the attribute that a builtin reads or writes by name."""
        entry = {
            "name": name,
            "owner": owner,
            "line": node.lineno,
            # The attribute is written by its name at run time: the model
            # holds no field for it unless the class writes it on the
            # receiver.
            "dynamic": True,
        }
        self.with_guard(entry, owner, name)
        if builtin == "getattr":
            self.reads.append(entry)
            return
        self.writes.append(entry)
        if self.is_receiver(target) \
                and name not in self.recorded_dynamic_fields:
            # The attribute of the receiver that the body writes by its
            # name is an instance attribute of the class, the same way
            # "self.total = 3" is one.
            self.recorded_dynamic_fields.add(name)
            self.receiver_writes.append({
                "name": name,
                "static": False,
                "line": node.lineno,
            })

    def is_receiver(self, node):
        """Whether an expression is the receiver of the method."""
        return isinstance(node, ast.Name) and node.id in ("self", "cls")

    def arguments_of(self, node):
        """The positional arguments of a call, as they were written.

        The list keeps the place of every argument: an argument that cannot
        be written down is None, so that the arguments behind it keep the
        number of the parameter they stand for. A keyword argument is not
        in the list: it names the parameter it stands for, and the names of
        the keyword arguments are read apart.
        """
        return [self.text_of(argument) for argument in node.args]

    def argument_count(self, node):
        """The number of arguments the call passes.

        The count is what tells two methods of the same name apart: a call
        that passes one argument cannot be a call of a method that takes
        two. A call that unpacks a list or a dictionary ("f(*items)") passes
        an unknown number of them, so the count is a lower bound there.
        """
        return len(node.args) + len(node.keywords)

    def record_attribute(self, node):
        if id(node) in self.call_targets:
            return
        owner = self.owner_of(node.value)
        write = isinstance(node.ctx, (ast.Store, ast.AugStore, ast.Del))
        entry = {"name": node.attr, "owner": owner, "line": node.lineno}
        # The guard says what the object the access is made on is.
        self.with_guard(entry, owner, node.attr, write)
        if self.is_super_call(node.value):
            # "super().total" reads the attribute of an ancestor. The
            # ancestor is not named by the source, so the access says that
            # it is one and the frontend looks the name up in the
            # ancestors of the class.
            entry["super"] = True
            entry["owner"] = None
        if isinstance(node.value, ast.Subscript):
            # The attribute belongs to the element of a container, as in
            # "registry[id].name". The model holds no field for the element
            # of a container, so the absence of the attribute is not a gap
            # in the model.
            entry["subscript"] = True
        if write:
            self.writes.append(entry)
            if self.is_receiver_attribute(node) \
                    and id(node) not in self.recorded_receiver_fields:
                self.receiver_writes.append({
                    "name": node.attr,
                    "static": False,
                    "line": node.lineno,
                })
        else:
            self.reads.append(entry)

    def is_receiver_attribute(self, node):
        """Whether a node is an attribute written on the receiver.

        The receiver is the receiver of the method, and it may be a local
        that holds an instance of the class: "obj = super().__new__(cls)"
        builds an object of the class, and the attributes written on it are
        the instance attributes of the class all the same.
        """
        if not (isinstance(node, ast.Attribute)
                and isinstance(node.value, ast.Name)):
            return False
        return (node.value.id in ("self", "cls")
                or node.value.id in self.instance_locals)

    def record_subscript(self, node):
        """Records the reach into the container of a subscript.

        A subscript is a data access: "cfg['key']" reads the data of the
        object that "cfg" holds, and "xs[0].name" reads an attribute of the
        element of "xs". The container is read as well, because the body has
        to hold it to reach the element, and the owner of the attribute of an
        element is the chain that leads to the container, so that the element
        is looked for where it is.
        """
        container = node.value
        if isinstance(container, ast.Attribute) and container.attr == "__dict__":
            # The dictionary of the attributes of the object:
            # "order.__dict__['total']" reaches the attribute "total" of
            # the object, the same way "order.total" does.
            self.record_dict_attribute(node)
            return
        if isinstance(container, ast.Attribute):
            # The container is an attribute of an object: the attribute is
            # read to reach the element.
            self.record_attribute(container)
            self.walk(container.value)
        else:
            self.walk(container)
        key = self.subscript_key(node)
        owner = self.owner_of(container)
        if owner and key:
            entry = {
                "name": key,
                "owner": owner,
                "line": node.lineno,
                # The name is a key of the data the owner holds, and not an
                # attribute of it, so the model holds no field for it.
                "subscript": True,
            }
            self.with_guard(entry, owner, key)
            if isinstance(node.ctx, (ast.Store, ast.AugStore, ast.Del)):
                self.writes.append(entry)
            else:
                self.reads.append(entry)
        self.walk(node.slice)

    def record_dict_attribute(self, node):
        """Records the attribute that the dictionary of the attributes reaches.

        "order.__dict__['total']" is the attribute "total" of the object,
        reached through the dictionary that holds the attributes at run
        time. The name is written down, so the access is a fact and not a
        guess. The attribute is dynamic in the same way the one of
        "setattr" is: the class may declare it or not.
        """
        container = node.value
        key = self.subscript_key(node)
        owner = self.owner_of(container.value)
        if not owner or not key:
            self.walk(container.value)
            return
        entry = {
            "name": key,
            "owner": owner,
            "line": node.lineno,
            # The attribute is reached through the dictionary of the
            # attributes, so the model holds no field for it unless the
            # class declares it.
            "dynamic": True,
        }
        self.with_guard(entry, owner, key)
        write = isinstance(node.ctx, (ast.Store, ast.AugStore, ast.Del))
        if write:
            self.writes.append(entry)
        else:
            self.reads.append(entry)
        if write and self.is_receiver(container.value) \
                and key not in self.recorded_dynamic_fields:
            # The attribute of the receiver that the body writes through
            # the dictionary is an instance attribute of the class, the same
            # way "self.total = 3" is one.
            self.recorded_dynamic_fields.add(key)
            self.receiver_writes.append({
                "name": key,
                "static": False,
                "line": node.lineno,
            })
        self.walk(container.value)

    def subscript_key(self, node):
        """The name of the piece of data that a subscript reads.

        Only a key that names the data is a name: an index or an expression
        says nothing about the piece of data that is read, and the model
        holds no name for it.
        """
        key = node.slice
        if isinstance(key, ast.Constant) and isinstance(key.value, str):
            return key.value
        return ""

    def owner_of(self, node):
        if isinstance(node, ast.Name):
            return node.id
        if isinstance(node, ast.Subscript):
            # The owner of a subscripted expression is the chain that leads
            # to the container: the expression reads an element of it, and
            # the chain is what names the object that holds the element.
            return self.owner_of(node.value)
        try:
            return ast.unparse(node)
        except Exception:
            return None

    def text_of(self, node):
        """The source text of an expression, or None."""
        if node is None:
            return None
        try:
            text = ast.unparse(node)
        except Exception:
            return None
        return text if text else None

    def names_of(self, node):
        """The names that the value may be one of.

        The value of an assignment may be a name, and the attribute then
        holds what that name holds. It may also be a choice - a conditional
        expression or a boolean operation - and the attribute then holds
        one of the names the choice offers. Anything else - a call, a read
        of an attribute, a literal - gives an object of its own, and the
        names it carries say nothing about what the attribute holds.
        """
        if node is None:
            return []
        if isinstance(node, ast.Name):
            return [node.id]
        if isinstance(node, ast.IfExp):
            return self.names_of(node.body) + self.names_of(node.orelse)
        if isinstance(node, ast.BoolOp):
            names = []
            for value in node.values:
                names.extend(self.names_of(value))
            return names
        return []


class Scope:
    """The names that one scope of a program binds and reads.

    A name that a body reads is either local to the body, a name of an
    enclosing function that the body closes over, or a name of the module.
    Only the last one is a read of a global variable, and only that one the
    analyzer is interested in.
    """

    def __init__(self, parent=None):
        self.parent = parent
        # The names the scope binds: the parameters, the names it writes to
        # and the names it imports.
        self.bound = set()
        # The names the scope reads.
        self.reads = set()
        # The names the scope declares global: they belong to the module
        # even where the scope writes to them.
        self.declared_global = set()
        # The scopes that stand inside this one.
        self.children = []

    def child(self):
        """The scope of a body that stands inside this one."""
        scope = Scope(self)
        self.children.append(scope)
        return scope

    def global_reads(self, hidden=frozenset()):
        """The names the scope reads that belong to the module.

        The names that an enclosing scope binds are the ones the scope closes
        over, and they are not reads of the module.
        """
        shadowed = hidden | self.bound
        out = set()
        for name in self.reads:
            if name in self.bound:
                continue
            if name in self.declared_global or name not in shadowed:
                out.add(name)
        for child in self.children:
            out |= child.global_reads(shadowed)
        return out

class ScopeCollector:
    """Finds the names that a body reads and that are not local to it."""

    def free_names(self, function, hidden=frozenset()):
        """The names the body of a callable reads that belong to the module.

        The hidden names are the ones that the enclosing bodies bind: a
        nested function closes over them, and a read of them is not a read
        of the module.

        :param function: the definition of the callable
        :param hidden: the names that the enclosing bodies bind
        :return: the names the body reads that are not local to it
        """
        scope = Scope(None)
        self.bind_arguments(scope, function.args)
        self.collect_body(scope, function.body)
        return scope.global_reads(hidden)

    def bind_arguments(self, scope, arguments):
        """Binds the names that the parameters of a callable bind."""
        for argument in list(getattr(arguments, "posonlyargs", [])) + list(arguments.args):
            scope.bound.add(argument.arg)
        for argument in arguments.kwonlyargs:
            scope.bound.add(argument.arg)
        if arguments.vararg is not None:
            scope.bound.add(arguments.vararg.arg)
        if arguments.kwarg is not None:
            scope.bound.add(arguments.kwarg.arg)

    def collect_body(self, scope, statements):
        """Collects the names of a body that stands in a scope."""
        self.declare_globals(scope, statements)
        for statement in statements:
            self.collect(scope, statement)

    def declare_globals(self, scope, statements):
        """Reads the names that a body declares global or nonlocal.

        The declarations are read before the body is walked: a name that is
        declared global is a name of the module even where the body writes
        to it.
        """
        for statement in statements:
            self.scan_declarations(scope, statement)

    def scan_declarations(self, scope, node):
        if node is None:
            return
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef, ast.Lambda)):
            # The declarations of a nested scope belong to that scope.
            return
        if isinstance(node, ast.Global):
            scope.declared_global.update(node.names)
            return
        if isinstance(node, ast.Nonlocal):
            # A nonlocal name belongs to an enclosing function.
            scope.bound.update(node.names)
            return
        for child in ast.iter_child_nodes(node):
            self.scan_declarations(scope, child)
    def collect(self, scope, node):
        if node is None:
            return
        if isinstance(node, (ast.Global, ast.Nonlocal)):
            # The declaration is read before the body is walked.
            return
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            # A nested function is a scope of its own. Its name belongs to
            # the enclosing scope, and so do the decorators and the default
            # values of its signature: they are read where the function is
            # written.
            scope.bound.add(node.name)
            for decorator in node.decorator_list:
                self.collect(scope, decorator)
            for default in self.defaults_of(node.args):
                self.collect(scope, default)
            # A nested function is a scope of its own: the body of it
            # belongs to the member that it is, and the reads of that body
            # are not reads of the member that holds it.
            return
        if isinstance(node, ast.ClassDef):
            # A class is a scope of its own. Its name belongs to the
            # enclosing scope, and so do the decorators and the bases.
            scope.bound.add(node.name)
            for decorator in node.decorator_list:
                self.collect(scope, decorator)
            for base in node.bases:
                self.collect(scope, base)
            for keyword in node.keywords:
                self.collect(scope, keyword.value)
            inner = scope.child()
            self.collect_body(inner, node.body)
            return
        if isinstance(node, ast.Lambda):
            inner = scope.child()
            self.bind_arguments(inner, node.args)
            self.collect(inner, node.body)
            return
        if isinstance(node, ast.Name):
            if isinstance(node.ctx, ast.Load):
                scope.reads.add(node.id)
            elif node.id not in scope.declared_global:
                scope.bound.add(node.id)
            return
        if isinstance(node, ast.Import):
            for alias in node.names:
                scope.bound.add(alias.asname or alias.name.split(".")[0])
            return
        if isinstance(node, ast.ImportFrom):
            for alias in node.names:
                scope.bound.add(alias.asname or alias.name)
            return
        if isinstance(node, ast.ExceptHandler):
            if node.name:
                scope.bound.add(node.name)
            self.collect(scope, node.type)
            for statement in node.body:
                self.collect(scope, statement)
            return
        if isinstance(node, (ast.ListComp, ast.SetComp, ast.GeneratorExp)):
            # A comprehension is a scope of its own.
            inner = scope.child()
            self.collect(inner, node.elt)
            for generator in node.generators:
                self.collect_generator(inner, generator)
            return
        if isinstance(node, ast.DictComp):
            inner = scope.child()
            self.collect(inner, node.key)
            self.collect(inner, node.value)
            for generator in node.generators:
                self.collect_generator(inner, generator)
            return
        if isinstance(node, ast.MatchAs):
            if node.name:
                scope.bound.add(node.name)
            self.collect(scope, node.pattern)
            return
        if isinstance(node, ast.MatchStar):
            if node.name:
                scope.bound.add(node.name)
            return
        if isinstance(node, ast.MatchMapping):
            if node.rest:
                scope.bound.add(node.rest)
            for key in node.keys:
                self.collect(scope, key)
            for pattern in node.patterns:
                self.collect(scope, pattern)
            return
        for child in ast.iter_child_nodes(node):
            self.collect(scope, child)

    def collect_generator(self, scope, generator):
        """Collects the names of one clause of a comprehension."""
        self.collect(scope, generator.target)
        self.collect(scope, generator.iter)
        for condition in generator.ifs:
            self.collect(scope, condition)

    def defaults_of(self, arguments):
        """The default values of the parameters of a callable."""
        out = list(arguments.defaults)
        out += [value for value in arguments.kw_defaults if value is not None]
        return out

def module_bindings(tree):
    """The names that the module binds outside of an assignment.

    The names are collected with the scope rules of the language: the
    body of a function is a scope of its own, the body of a class is a
    scope of its own, the body of a lambda is a scope of its own and the
    name of a comprehension belongs to the comprehension. Every name
    that the module binds is a global of the module.

    :param tree: the syntax tree of the module
    :return: the names that the module binds, and what each of them holds
    """
    names = {}

    def text_of(node):
        if node is None:
            return None
        try:
            text = ast.unparse(node)
        except Exception:
            return None
        return text if text else None

    def walk(node):
        for child in ast.iter_child_nodes(node):
            if isinstance(child, (ast.FunctionDef, ast.AsyncFunctionDef,
                                  ast.ClassDef, ast.Lambda)):
                # A definition is a scope of its own, and the names that
                # its body binds are not names of the module.
                continue
            if isinstance(child, ast.comprehension):
                # The name of a comprehension belongs to the
                # comprehension: "[item for item in items]" binds the
                # name "item" inside the comprehension and not in the
                # module.
                walk(child.iter)
                for condition in child.ifs:
                    walk(condition)
                continue
            if isinstance(child, ast.ExceptHandler):
                # The clause binds the name of the exception it caught:
                # "except ValueError as error:" binds the name "error".
                if isinstance(child.name, str) and child.name:
                    names.setdefault(child.name, {
                        "line": child.lineno,
                        "type": text_of(child.type),
                    })
                walk(child)
                continue
            if isinstance(child, ast.Name) and isinstance(child.ctx, ast.Store):
                names.setdefault(child.id, {
                    "line": child.lineno,
                    "type": None,
                })
            walk(child)

    walk(tree)
    return names


def python_files(root):
    """Every Python file under the root, in a stable order."""
    found = []
    for directory, subdirectories, names in os.walk(root):
        subdirectories[:] = sorted(
            name for name in subdirectories
            if name not in SKIPPED_DIRECTORIES and not name.startswith(".")
        )
        for name in sorted(names):
            if name.endswith(".py"):
                found.append(os.path.join(directory, name))
    return found


def module_imports(tree):
    """The import statements of the module itself.

    An import inside a function is a local one: it binds a name in the body
    of that function, and it is not a dependency of the module on another
    one. An import inside a block of the module, as the body of a "try" or
    the arm of an "if", binds a name of the module all the same: a block is
    not a scope of its own, and the name is a name of the module.
    """
    found = []

    def walk(node, fallback=False):
        for child in ast.iter_child_nodes(node):
            if isinstance(child, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
                # A scope of its own: an import inside it binds a name of
                # that scope, and not a name of the module.
                continue
            if isinstance(child, (ast.Import, ast.ImportFrom)):
                found.append((child, fallback))
                continue
            # The arm of an "except" clause is a fallback: the import
            # there binds the name only when the import before it failed.
            walk(child, fallback or isinstance(child, ast.ExceptHandler))

    walk(tree)
    return found


def imported_names(node):
    """The names that an import binds.

    An import binds a name in the scope it stands in: "import shop" binds
    the name "shop", and "from shop.models import Order as Purchase" binds
    the name "Purchase". A star import binds every name of the module,
    and the source does not write them down.
    """
    out = []
    for alias in node.names:
        if alias.name == "*":
            continue
        if isinstance(node, ast.Import):
            out.append(alias.asname or alias.name.split(".")[0])
        else:
            out.append(alias.asname or alias.name)
    return out


def import_records(node, fallback=False):
    """The facts of an import statement.

    The name of the module that is imported is the dotted path of the
    module, and the level says how many dots the import had in front of
    it: a level of zero is an absolute import, and a level of one is an
    import of the package the module lives in.

    An import in the arm of an "except" clause is a fallback: it binds
    the name only when the import before it failed, and it does not
    override the import that came first.
    """
    if isinstance(node, ast.Import):
        out = []
        for alias in node.names:
            out.append({
                "module": alias.name,
                "level": 0,
                # "import a.b" binds the name "a", and "import a.b as c"
                # binds the name "c".
                "names": [alias.asname or alias.name.split(".")[0]],
                # The name the import binds stands for the module it
                # names.
                "sources": [alias.name],
                # The import binds a module: the name stands for the
                # module it names.
                "bindsModule": True,
                "fallback": fallback,
                "line": node.lineno,
            })
        return out
    return [{
        "module": node.module or "",
        "level": node.level,
        "names": [alias.asname or alias.name for alias in node.names],
        # The name the import binds stands for the name the import
        # takes it from: "from . import types as t" binds the name "t"
        # to the name "types" of the package.
        "sources": [alias.name for alias in node.names],
        # The import binds names of a module: the name stands for what
        # the module holds under it, and not for the module itself.
        "bindsModule": False,
        "fallback": fallback,
        "line": node.lineno,
    }]


def dump_file(path):
    with open(path, "r", encoding="utf-8", errors="replace") as handle:
        source = handle.read()
    tree = ast.parse(source, filename=path)
    dumper = FileDumper(path, source)
    # The constructors of the classes are known before the walk: a
    # function that a class takes as its constructor builds the object of
    # that class.
    dumper.collect_constructors(tree)
    # The names that the module declares, the classes that it builds with
    # the factory of the standard library and the globals that it binds
    # by name are known before the walk as well.
    dumper.collect_module_names(tree)
    dumper.collect_tuple_aliases(tree)
    dumper.collect_global_names(tree)
    dumper.collect_runtime_classes(tree)
    dumper.collect_typing_names(tree)
    for statement in tree.body:
        dumper.visit(statement)
    # The names that the module binds in another shape than an assignment
    # are read apart: a loop, a "with", an "except" clause and a walrus
    # bind names that the visitor does not record.
    dumper.collect_module_bindings(tree)
    # The imports of the module are read apart: an import inside a function
    # is a local one, and the visitor would not tell the two apart.
    for statement, fallback in module_imports(tree):
        dumper.collect_import(statement, fallback)
    # The attributes that the module gives to the classes of its own belong
    # to the classes, and they are read after the walk: the class may be
    # declared before or after the assignment.
    dumper.apply_class_fields()
    dumper.apply_field_types()
    return {
        "path": path,
        "classes": dumper.classes,
        "functions": dumper.functions,
        "globals": dumper.globals,
        "imports": dumper.imports,
        # The names that the module binds to a class that it creates at run
        # time.
        "runtimeClasses": dumper.runtime_classes,
        # The objects whose members the module hands on to itself.
        "reexports": dumper.reexports,
        # The calls that the module itself makes.
        "helperCalls": dumper.helper_calls,
        # The calls that the module itself makes, as facts of their own.
        "calls": dumper.calls,
        # The functions that the classes of the module take as their
        # constructor.
        "constructors": dumper.constructors,
    }


def module_path_of(root, path):
    """The path of the module that a file holds, as it is imported under.

    "xml/dom/minicompat.py" is the module "xml.dom.minicompat", and
    "xml/dom/__init__.py" is the package "xml.dom".
    """
    relative = os.path.relpath(path, root)
    if relative.endswith(".py"):
        relative = relative[:-3]
    parts = relative.split(os.sep)
    if parts and parts[-1] == "__init__":
        parts = parts[:-1]
    return ".".join(parts)


def literal_of(text):
    """The name that a literal of a string holds, or None.

    A literal of a string is written with its quotes, and the name it
    holds is what stands between them. A name that is not a literal
    holds no name at all.
    """
    if len(text) < 2:
        return None
    quote = text[0]
    if quote not in ("'", '"'):
        return None
    if text[-1] != quote:
        return None
    return text[1:-1]


def helpers_of(facts, modules):
    """The helpers that the module may call, and what they give.

    A helper may be a function of the module itself, and it may be a
    function of another module of the project: the module
    "xml/dom/minidom.py" takes the helper "defproperty" from the module
    "xml/dom/minicompat.py" with a star import.
    """
    found = {}
    for function in facts["functions"]:
        given = function.get("givesAttributes")
        if given:
            found[function["name"]] = given
    for imported in facts["imports"]:
        if imported.get("level"):
            # A relative import names a module of the package, and the
            # path of that module is not written down.
            continue
        target = modules.get(imported.get("module"))
        if target is None:
            continue
        names = imported.get("names") or []
        for function in target["functions"]:
            given = function.get("givesAttributes")
            if not given:
                continue
            if "*" in names or function["name"] in names:
                found.setdefault(function["name"], given)
    return found


def apply_helper_calls(root, files):
    """Gives the attributes that the helpers give to the classes.

    A helper may give an attribute to the class it is handed:
    "defproperty(cls, name, doc)" gives the attribute "name" to the class
    "cls", and the module calls it with a class of its own and with the
    name of the attribute. The attribute is a class attribute, and the
    class holds it all the same.
    """
    modules = {}
    for facts in files:
        modules[module_path_of(root, facts["path"])] = facts
    for facts in files:
        helpers = helpers_of(facts, modules)
        if not helpers:
            continue
        classes = {}
        for definition in facts["classes"]:
            classes.setdefault(definition["name"], []).append(definition)
        for call in facts.get("helperCalls") or []:
            given = helpers.get(call["name"])
            if not given:
                continue
            arguments = call.get("arguments") or []
            for holder, name in given:
                if len(arguments) < max(holder, name):
                    continue
                target = arguments[holder - 1]
                attribute = arguments[name - 1]
                if not target.isidentifier():
                    continue
                held = literal_of(attribute)
                if held is None:
                    continue
                for definition in classes.get(target, []):
                    definition["fields"].append({
                        "name": held,
                        "static": True,
                        "type": None,
                        "builtin": None,
                        "line": call["line"],
                        "end": call["line"],
                    })


def apply_constructor_fields(files):
    """Gives the attributes that the constructor of a class writes.

    A class may take its constructor from a function of the module:
    "partialmethod.__new__ = _partial_new". The function builds the object
    of the class, and the attributes that it writes on the object are the
    instance attributes of the class.
    """
    for facts in files:
        constructors = facts.get("constructors") or {}
        if not constructors:
            continue
        classes = {}
        for definition in facts["classes"]:
            classes.setdefault(definition["name"], []).append(definition)
        for function in facts["functions"]:
            names = constructors.get(function["name"])
            if not names:
                continue
            for attribute in function.get("selfFields") or []:
                for class_name in names:
                    for definition in classes.get(class_name, []):
                        held = any(field["name"] == attribute["name"]
                                   for field in definition["fields"])
                        if held:
                            continue
                        field = dict(attribute)
                        field["type"] = None
                        field["end"] = attribute.get("line")
                        definition["fields"].append(field)


def main(argv):
    if len(argv) < 3:
        sys.stderr.write("usage: ast_dump.py <source-root> <output.json>" + chr(10))
        return 2
    root = argv[1]
    output = argv[2]

    files = []
    errors = []
    for path in python_files(root):
        try:
            files.append(dump_file(path))
        except SyntaxError as error:
            errors.append({
                "path": path,
                "line": error.lineno or 1,
                "message": error.msg or "syntax error",
            })
        except Exception as error:  # a file that cannot be read at all
            errors.append({
                "path": path,
                "line": 1,
                "message": str(error),
            })

    # The helpers of the project are known once every module is read:
    # a helper of another module may give an attribute to a class of this
    # one.
    apply_helper_calls(root, files)
    apply_constructor_fields(files)
    with open(output, "w", encoding="utf-8") as handle:
        json.dump({"files": files, "errors": errors}, handle, ensure_ascii=False)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
