#!/usr/bin/env node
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

/**
 * Reads an ArkTS project and writes the model of the architecture analyzer.
 *
 * The analyzer is written in Java, but ArkTS has an authoritative parser
 * already: the compiler of OpenHarmony, which is a fork of the compiler of
 * TypeScript that knows the ETS paradigm. This script uses it, so the facts
 * the analyzer works on are the facts the compiler sees and not the facts of
 * a hand written approximation.
 *
 * The compiler of ArkTS is the one that is required here, and not the
 * compiler of TypeScript: a component of ArkTS is written with the keyword
 * "struct", and the compiler of ArkTS parses it into a node of its own,
 * "StructDeclaration", with its decorators and its members attached. The
 * compiler of TypeScript does not know that keyword at all.
 *
 * The script writes the model in the language-neutral form of the core. That
 * form is the contract between a frontend and the core: the Java frontend
 * reads it and never looks at ArkTS source itself. This is the whole point
 * of the design - the core knows the model, not the language, and the
 * language does not have to be the one the core is written in.
 *
 * Usage:
 *     node arkts_model.js <source-root> <output.json> [excludes]
 *
 * The third argument is the JSON array of the path fragments to skip. It has
 * the same meaning as the excludes of a parse request: a fragment is matched
 * against the path of a file, with the slashes of the platform.
 *
 * The script never fails the whole run because of one broken file: a file
 * that cannot be parsed is reported on the standard error and the rest of the
 * project is still written.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const ts = require('@ohos/typescript');

/** The package that holds the files of the source root itself. */
const ROOT_PACKAGE = '_root';

/** The language the model is written in. */
const LANGUAGE = 'arkts';

/**
 * The extensions that hold the sources of the language.
 *
 * A project of ArkTS may hold TypeScript files as well: the language of
 * OpenHarmony is a branch of TypeScript, and a mixed project writes part of
 * its code in ".ts". The compiler of ArkTS reads both, with the script kind
 * that belongs to the extension of the file.
 */
const SOURCE_SUFFIXES = ['.ets', '.ts'];

/** The directories that hold no project code. */
const SKIPPED_DIRECTORIES = new Set([
  '.git', '.hg', '.svn', 'node_modules', 'dist', 'build', 'out', 'target',
  'coverage', '.idea', '.vscode', '.cache', '.next', '.nuxt', '.gradle',
  '__pycache__', '.venv', 'venv', '.tox', '.mypy_cache',
]);

/**
 * The types of the language itself.
 *
 * They belong to ArkTS and not to the model of a project, so a reference
 * to one of them is not a gap in the model.
 */
const AMBIENT_TYPES = new Set([
  'any', 'unknown', 'never', 'void', 'undefined', 'null', 'object', 'string',
  'number', 'boolean', 'symbol', 'bigint', 'this', 'Array', 'ReadonlyArray',
  'Promise', 'Map', 'ReadonlyMap', 'Set', 'ReadonlySet', 'WeakMap', 'WeakSet',
  'Date', 'RegExp', 'Error', 'TypeError', 'RangeError', 'SyntaxError', 'JSON',
  'Math', 'Object', 'Function', 'Boolean', 'Number', 'String', 'Symbol',
  'BigInt', 'Record', 'Partial', 'Required', 'Readonly', 'Pick', 'Omit',
  'Exclude', 'Extract', 'NonNullable', 'ReturnType', 'Parameters', 'Awaited',
  'Iterable', 'Iterator', 'IterableIterator', 'AsyncIterable', 'AsyncIterator',
  'Generator', 'AsyncGenerator', 'ArrayBuffer', 'Uint8Array', 'Int8Array',
  'Uint16Array', 'Int32Array', 'Float32Array', 'Float64Array', 'ArrayLike',
  'Buffer', 'Console', 'Element', 'HTMLElement', 'Event', 'EventTarget',
  'NodeJS',
]);

/**
 * The types of the language that are written as a keyword.
 *
 * A keyword type is a name of a type and not a reference to one, but a
 * report wants to show it as well.
 */
const KEYWORD_TYPES = new Set([
  ts.SyntaxKind.StringKeyword, ts.SyntaxKind.NumberKeyword, ts.SyntaxKind.BooleanKeyword,
  ts.SyntaxKind.VoidKeyword, ts.SyntaxKind.AnyKeyword, ts.SyntaxKind.UnknownKeyword,
  ts.SyntaxKind.NeverKeyword, ts.SyntaxKind.ObjectKeyword, ts.SyntaxKind.SymbolKeyword,
  ts.SyntaxKind.BigIntKeyword, ts.SyntaxKind.UndefinedKeyword, ts.SyntaxKind.NullKeyword,
  ts.SyntaxKind.IntrinsicKeyword,
]);

/**
 * The decorators of the language of the user interface.
 *
 * A decorator says what a declaration is for: @Component and @Entry make a
 * component, @State, @Prop, @Link, @Provide and @Consume say how the state
 * of a component is bound, and @Builder and @BuilderParam say that a method
 * builds a part of the interface.
 *
 * A decorator is not a modifier. It does not say whether a declaration is
 * public, and it does not hide the declaration it stands in front of.
 */
const ARKUI_DECORATORS = new Set([
  'Component', 'ComponentV2', 'Entry', 'Preview', 'Reusable', 'Concurrent', 'Render',
  'Prop', 'State', 'Link', 'Provide', 'Consume', 'ObjectLink', 'Observed',
  'Local', 'Event', 'Monitor',
  'ObjectProp', 'Watch', 'Require', 'Type', 'Param', 'Once',
  'Builder', 'BuilderParam',
]);

/**
 * The builders of the user interface of ArkUI.
 *
 * A builder is a function of the framework that the project calls without a
 * receiver: Column() { Text('x') } is the way a component writes the tree of
 * its interface. The framework is not part of the project, so the compiler
 * does not know these names and the frontend has to know them itself.
 *
 * The list is the one of ArkUI of OpenHarmony: the containers, the basic
 * components, the pickers and the two functions that write a part of a tree
 * over a list. A name that is not in the list is not a builder, and a call of
 * it stays what it was: a name that the model does not hold.
 */
const ARKUI_BUILDERS = new Set([
  // The containers.
  'Column', 'Row', 'Flex', 'Stack', 'Grid', 'GridRow', 'GridCol', 'GridItem',
  'List', 'ListItem', 'Scroll', 'Swiper', 'SwiperItem', 'Tabs', 'TabContent',
  'Navigation', 'NavDestination', 'NavRouter', 'NavPathStack', 'SideBarContainer',
  'Split', 'WaterFlow', 'FlowItem', 'RelativeContainer', 'Panel', 'FormComponent',
  'Menu', 'MenuItem', 'MenuItemGroup', 'SubMenu', 'MenuBar',
  // The basic components.
  'Text', 'Span', 'Image', 'Video', 'Audio', 'Canvas', 'Button', 'TextInput',
  'TextArea', 'Search', 'Toggle', 'Checkbox', 'Radio', 'Select', 'Slider',
  'Progress', 'LoadingProgress', 'Divider', 'Blank', 'Badge', 'Chip', 'Countdown',
  'DataPanel', 'Gauge', 'ImageAnimator', 'QRCode', 'Marquee', 'RichEditor',
  'SymbolGlyph', 'XComponent', 'TextClock', 'TextTimer', 'Hyperlink', 'SaveButton',
  'PasteButton', 'RemoteWindow', 'AlphabetIndexer', 'ContentSlot',
  // The pickers.
  'DatePicker', 'DatePickerDialog', 'TimePicker', 'TimePickerDialog',
  'MonthPicker', 'MonthPickerDialog', 'YearPicker', 'YearPickerDialog',
  'CalendarPicker', 'TextPicker',
  // The functions that write a part of a tree over a list.
  'ForEach', 'LazyForEach', 'Repeat',
]);

/**
 * The levels of visibility, as the contract of the core names them.
 */
const VISIBILITY_PUBLIC = 'PUBLIC';
const VISIBILITY_PROTECTED = 'PROTECTED';
const VISIBILITY_PRIVATE = 'PRIVATE';

/**
 * The kinds of reference the script counts.
 *
 * They are the kinds of the core: a name of a type, the read of an
 * attribute, the call of a member, the supertype of a type and the read of
 * a global variable. They are told apart because they are resolved in
 * different ways and they fail in different ways.
 */
const REFERENCE_TYPE = 'TYPE';
const REFERENCE_FIELD = 'FIELD';
const REFERENCE_CALL = 'CALL';
const REFERENCE_INHERIT = 'INHERIT';
const REFERENCE_GLOBAL = 'GLOBAL';

/**
 * The kinds of reference, in the order the core names them.
 *
 * A kind that was not looked for is not written out. The kinds the script
 * does not count are only here to hold the order of the core.
 */
const REFERENCE_KINDS = ['TYPE', 'FIELD', 'CALL', 'INHERIT', 'GLOBAL'];

/**
 * Why a reference was not found.
 *
 * A name that the project should hold and does not is a gap in the model.
 * The wording of the gap is not written here: the core owns it and derives
 * it from the kind of the reference, so that a missing attribute reads the
 * same in a project of this language and in a Java one. The name of the kind
 * travels along, and the core turns it into the sentence.
 */

/**
 * The options of the compiler.
 *
 * The compiler is asked for the truth about the types and not for a program
 * to run: the model is written from what the compiler knows and nothing is
 * emitted. The libraries of the language belong to the program as well,
 * because a type of the language that is unknown is a type that is wrong.
 */
function compilerOptions() {
  return {
    allowJs: false,
    checkJs: false,
    target: ts.ScriptTarget.ES2020,
    module: ts.ModuleKind.CommonJS,
    moduleResolution: ts.ModuleResolutionKind.NodeJs,
    noEmit: true,
    skipLibCheck: true,
    strict: false,
    // ArkTS writes its components with the decorators of the language.
    experimentalDecorators: true,
  };
}

// ---------------------------------------------------------------------------
// The entry point
// ---------------------------------------------------------------------------

function main(argv) {
  if (argv.length < 2) {
    process.stderr.write('usage: arkts_model.js <source-root> <output.json> [excludes]\n');
    return 2;
  }
  // The compiler that reads the project is named, so that a run says which
  // one it was.
  process.stderr.write('[arkts] the compiler of ArkTS reports the version '
    + ts.version + String.fromCharCode(10));
  const root = path.resolve(argv[0]);
  const output = path.resolve(argv[1]);
  const excludes = readExcludes(argv);
  const model = buildModel(root, excludes);
  const directory = path.dirname(output);
  if (directory && !fs.existsSync(directory)) {
    fs.mkdirSync(directory, { recursive: true });
  }
  fs.writeFileSync(output, JSON.stringify(model, null, 2), 'utf8');
  return 0;
}

// The first two entries of the arguments are the runtime and the script.
process.exit(main(process.argv.slice(2)));

/**
 * The path fragments to skip.
 *
 * They are read from the third argument or from the environment, because the
 * command line of Windows does not carry a JSON array from one program to
 * another: the quotes of the array are lost on the way. The environment
 * carries them as they are.
 */
function readExcludes(argv) {
  const candidates = [];
  if (argv.length > 2 && argv[2]) {
    candidates.push(argv[2]);
  }
  if (process.env.ARCHANALYZER_EXCLUDES) {
    candidates.push(process.env.ARCHANALYZER_EXCLUDES);
  }
  for (const candidate of candidates) {
    try {
      const parsed = JSON.parse(candidate);
      if (Array.isArray(parsed)) {
        return parsed;
      }
    } catch (error) {
      process.stderr.write('[arkts warning] the excludes are not readable: '
        + error.message + '\n');
    }
  }
  return [];
}

// ---------------------------------------------------------------------------
// The model
// ---------------------------------------------------------------------------

/**
 * Builds the language-neutral model of a project.
 *
 * The model is built in two steps. The first one registers the packages, the
 * types and their members. The second one draws the edges between them. The
 * order matters: an edge may point at a type that lives in another file of
 * the project, so every type has to be known before any edge is drawn.
 */
function buildModel(root, excludes) {
  const files = collectFiles(root, excludes).map(function (file) {
    return parseFile(file);
  }).filter(function (file) {
    // A file that the compiler could not read is not in the model, and the
    // rest of the project still is.
    return file !== null;
  });
  const byPath = new Map();
  for (const file of files) {
    byPath.set(normalizePath(file.path), file);
  }
  for (const file of files) {
    file.projectFiles = byPath;
    collectImports(file);
  }
  const ctx = {
    root: root,
    files: files,
    byPath: byPath,
    options: compilerOptions(),
    packages: new Map(),
    types: new Map(),
    typeByDeclaration: new Map(),
    attributes: new Map(),
    members: new Map(),
    builders: new Map(),
    relations: [],
    references: {
      total: 0,
      unresolved: 0,
      byKind: new Map(),
      unresolvedSamples: [],
    },
  };

  buildPackages(ctx);
  buildPackageImports(ctx);
  collectTypes(ctx);
  recordUnusedImports(ctx);
  ctx.checker = createChecker(ctx);
  resolveTypeNames(ctx);
  markAccessors(ctx);
  analyseMembers(ctx);
  recordGlobalAccesses(ctx);
  registerBuilders(ctx);
  buildRelations(ctx);

  return {
    // The version of the model contract of the core. The script writes the
    // facts of version 5 (the packages a package imports), so it declares it.
    version: 5,
    name: LANGUAGE + '-analysis',
    language: LANGUAGE,
    commentStyle: 'C_LIKE',
    packages: packageList(ctx),
    types: typeList(ctx),
    relations: ctx.relations,
    references: referenceDto(ctx),
  };
}

// ---------------------------------------------------------------------------
// The files
// ---------------------------------------------------------------------------

/** Every source file of the project under the root, in a stable order. */
function collectFiles(root, excludes) {
  const found = [];
  const walk = (directory) => {
    let entries;
    try {
      entries = fs.readdirSync(directory, { withFileTypes: true });
    } catch (error) {
      return;
    }
    entries.sort(function (a, b) { return a.name < b.name ? -1 : (a.name > b.name ? 1 : 0); });
    for (const entry of entries) {
      const full = path.join(directory, entry.name);
      if (entry.isDirectory()) {
        if (SKIPPED_DIRECTORIES.has(entry.name)) {
          continue;
        }
        if (isExcluded(full, excludes)) {
          continue;
        }
        walk(full);
      } else if (entry.isFile()) {
        if (!isSourceFile(entry.name) || isExcluded(full, excludes)) {
          continue;
        }
        found.push(full);
      }
    }
  };
  walk(root);
  return found;
}

/**
 * Whether the file is a source of ArkTS.
 *
 * A source of ArkTS is a file whose name ends with ".ets" or with ".ts".
 * A declaration file (".d.ts") states the shape of a type without writing
 * it, so it holds no code of the project and is not read. The declarations of
 * the language live in files with another extension and are not read either.
 */
function isSourceFile(name) {
  const lower = name.toLowerCase();
  if (lower.endsWith('.d.ts')) {
    return false;
  }
  return SOURCE_SUFFIXES.some(function (suffix) { return lower.endsWith(suffix); });
}

/**
 * Whether the path is skipped.
 *
 * The rule is the one of the core: a fragment is matched against the path
 * with the slashes of the platform, and a fragment that does not start with a
 * slash gets one.
 */
function isExcluded(filePath, excludes) {
  if (!excludes || excludes.length === 0) {
    return false;
  }
  let normalized = filePath.replace(/\\/g, '/');
  if (normalized.indexOf('/') !== 0) {
    normalized = '/' + normalized;
  }
  for (const raw of excludes) {
    if (!raw) {
      continue;
    }
    let fragment = String(raw).replace(/\\/g, '/');
    if (fragment.indexOf('/') !== 0) {
      fragment = '/' + fragment;
    }
    if (normalized.indexOf(fragment) >= 0) {
      return true;
    }
  }
  return false;
}

/**
 * Reads a file and parses it with the compiler of ArkTS.
 *
 * A file that the compiler cannot read is reported on the standard error and
 * left out of the model: a tree that is broken holds facts the source does
 * not hold, and one broken file must not take the rest of the project down.
 */
function parseFile(file) {
  let text = '';
  try {
    text = fs.readFileSync(file, 'utf8');
  } catch (error) {
    process.stderr.write('[arkts error] ' + file + ': ' + error.message + '\n');
    return null;
  }
  // The compiler of ArkTS knows the extension of the language and reads the
  // file as what it is: a component is a struct, and not a class that was
  // written in the place of one.
  let sourceFile = null;
  try {
    sourceFile = ts.createSourceFile(file, text, ts.ScriptTarget.Latest, true);
  } catch (error) {
    process.stderr.write('[arkts error] ' + file + ': ' + error.message + '\n');
    return null;
  }
  const diagnostics = sourceFile.parseDiagnostics || [];
  if (diagnostics.length > 0) {
    // The compiler of ArkTS knows the syntax of the language of OpenHarmony
    // of the time it was built, and the declarative syntax of the interface
    // of ArkUI is newer than that compiler: the compiler reports the parts
    // of it that it cannot read.
    //
    // A file whose diagnostics are all of that kind is kept: the tree the
    // compiler recovered holds the declarations of the file, and the
    // statements it could not read are the attributes of the nodes of the
    // interface, which the model holds neither way. A file that holds a
    // syntax error of another kind is left out of the model: the tree of
    // the compiler is not the tree of the source, and a wrong tree is worse
    // than no tree.
    const lines = text.split(/\r\n|\r|\n/);
    let unread = 0;
    let unknown = 0;
    for (const diagnostic of diagnostics) {
      const line = sourceFile.getLineAndCharacterOfPosition(diagnostic.start).line + 1;
      const message = ts.flattenDiagnosticMessageText(diagnostic.messageText, ' ');
      if (isArkUiSyntax(lines, line - 1)) {
        unread++;
        continue;
      }
      unknown++;
      process.stderr.write('[arkts error] ' + file + ':' + line + ': ' + message + '\n');
    }
    if (unknown > 0) {
      return null;
    }
    process.stderr.write('[arkts note] ' + file + ': the compiler of ArkTS cannot read '
      + unread + ' parts of the syntax of ArkUI; the file is in the model as far'
      + ' as the compiler recovered it' + '\n');
  }
  const parsed = {
    path: file,
    text: text,
    sourceFile: sourceFile,
    lines: text.split(/\r\n|\r|\n/),
    lineStarts: lineStarts(text),
    commentByLine: new Map(),
    packageFqn: ROOT_PACKAGE,
    expectedTypes: new Set(),
    importedModules: new Set(),
    declaredTypes: [],
  };
  parsed.commentByLine = commentIndex(parsed);
  return parsed;
}

/**
 * Whether a line carries the syntax of ArkUI that the compiler of ArkTS
 * cannot read.
 *
 * The declarative syntax of the interface of ArkUI is newer than the
 * compiler that travels with this repository, and the compiler reports the
 * parts of it that it does not know: the chain of the attributes of a node
 * - a line that begins with a dot, or with the brace that closes the block
 * of a node - the decorator of a memo and the lazy import.
 *
 * The line is read as it is written in the source, so the criterion does
 * not depend on the wording of the diagnostic.
 */
function isArkUiSyntax(lines, line) {
  const text = (lines[line] || '').trim();
  if (text.startsWith('.')) {
    return true;
  }
  if (text.startsWith('}') && text.indexOf('(') >= 0) {
    return true;
  }
  if (text.indexOf('@memo') >= 0) {
    return true;
  }
  if (text.startsWith('import lazy')) {
    return true;
  }
  return false;
}

/** The offset of the first character of every line. */
function lineStarts(text) {
  const starts = [0];
  for (let index = 0; index < text.length; index++) {
    const character = text.charAt(index);
    if (character === '\n') {
      starts.push(index + 1);
    } else if (character === '\r') {
      if (text.charAt(index + 1) === '\n') {
        index++;
      }
      starts.push(index + 1);
    }
  }
  return starts;
}

/**
 * The comments of a file, by line.
 *
 * The scanner of the compiler knows where the comments are, and it knows it
 * better than a search for "//" does: a comment marker inside a string is
 * not a comment.
 */
function commentIndex(file) {
  const byLine = new Map();
  let ranges = [];
  try {
    const scanner = ts.createScanner(ts.ScriptTarget.Latest, false, ts.LanguageVariant.Standard, file.text);
    let token = scanner.scan();
    while (token !== ts.SyntaxKind.EndOfFileToken) {
      if (token === ts.SyntaxKind.SingleLineCommentTrivia || token === ts.SyntaxKind.MultiLineCommentTrivia) {
        ranges.push([scanner.getTokenPos(), scanner.getTextPos()]);
      }
      token = scanner.scan();
    }
  } catch (error) {
    ranges = [];
  }
  for (const range of ranges) {
    const from = lineOfPosition(file, range[0]);
    const to = lineOfPosition(file, Math.max(range[0], range[1] - 1));
    for (let line = from; line <= to; line++) {
      if (!byLine.has(line)) {
        byLine.set(line, []);
      }
      byLine.get(line).push(range);
    }
  }
  return byLine;
}

/** The line of a position, counted from one. */
function lineOfPosition(file, position) {
  const starts = file.lineStarts;
  let low = 0;
  let high = starts.length - 1;
  while (low < high) {
    const middle = Math.ceil((low + high) / 2);
    if (starts[middle] <= position) {
      low = middle;
    } else {
      high = middle - 1;
    }
  }
  return low + 1;
}

/** The line of a node, counted from one. */
function lineOf(file, position) {
  return file.sourceFile.getLineAndCharacterOfPosition(position).line + 1;
}

/**
 * The names that the file expects to find in the project.
 *
 * A name that is imported from a relative path belongs to the project: when
 * the project does not hold it, the model misses a type that is really there.
 * A name that comes from a package belongs to a library, and its absence
 * from the model is not a gap in it.
 */
function collectImports(file) {
  for (const statement of file.sourceFile.statements) {
    const reExport = ts.isExportDeclaration(statement);
    if (!ts.isImportDeclaration(statement) && !reExport) {
      continue;
    }
    const specifier = statement.moduleSpecifier;
    // An export declaration without a module specifier - `export { A }` -
    // names no module, and the compiler of ArkTS does not guard against a
    // missing specifier, so it is checked here.
    if (!specifier || !ts.isStringLiteral(specifier)) {
      continue;
    }
    const moduleName = specifier.text;
    if (!moduleName.startsWith('./') && !moduleName.startsWith('../')) {
      continue;
    }
    recordImport(file, moduleName);
    if (reExport) {
      // A re-export names the module, so the package graph follows it. The
      // names it hands out are not bound in the file that writes it, so they
      // are not imports of that file.
      continue;
    }
    const clause = statement.importClause;
    if (!clause || !clause.namedBindings || !ts.isNamedImports(clause.namedBindings)) {
      continue;
    }
    for (const element of clause.namedBindings.elements) {
      const imported = element.propertyName ? element.propertyName.text : element.name.text;
      if (declaresType(file, moduleName, imported)) {
        file.expectedTypes.add(element.name.text);
      }
    }
  }
}

/**
 * Records the module that an import names.
 *
 * <p>The import is a dependency of the module that writes it on the module
 * it names, whether the body of the module calls a member of it or not, so
 * the file keeps the module it reaches: the package graph follows the
 * imports and not only the members that are called.
 */
function recordImport(file, moduleName) {
  const target = resolveModule(file, moduleName);
  if (target) {
    file.importedModules.add(normalizePath(target.path));
  }
}

/** Whether the file a relative import points at declares a type of that name. */
function declaresType(file, moduleName, name) {
  const target = resolveModule(file, moduleName);
  if (!target) {
    return false;
  }
  for (const statement of target.sourceFile.statements) {
    if (isStruct(statement) && statement.name && statement.name.text === name) {
      return true;
    }
    if (ts.isClassDeclaration(statement) && statement.name && statement.name.text === name) {
      return true;
    }
    if (ts.isInterfaceDeclaration(statement) && statement.name.text === name) {
      return true;
    }
    if (ts.isEnumDeclaration(statement) && statement.name.text === name) {
      return true;
    }
    // A type alias is a name of a type as well, so an import of it is an
    // import of a type and not an import of a value.
    if (ts.isTypeAliasDeclaration(statement) && statement.name.text === name) {
      return true;
    }
  }
  return false;
}

/**
 * The file a relative import points at, when it is one of the project files.
 *
 * The compiler of ArkTS resolves a relative name to a file of the project on
 * its own, because the extensions of the language are ones it knows. The
 * order is the one of the compiler: the file of the language comes first,
 * and the file of the directory comes after the files.
 */
function resolveModule(file, moduleName) {
  const directory = path.dirname(file.path);
  const base = path.resolve(directory, moduleName);
  const candidates = [];
  // A name that already carries the extension of the language points at the
  // file it names and is not extended a second time.
  const lower = moduleName.toLowerCase();
  const named = SOURCE_SUFFIXES.some(function (suffix) { return lower.endsWith(suffix); });
  if (named) {
    candidates.push(base);
  }
  for (const suffix of SOURCE_SUFFIXES) {
    candidates.push(base + suffix);
  }
  for (const suffix of SOURCE_SUFFIXES) {
    candidates.push(path.join(base, 'index' + suffix));
  }
  for (const candidate of candidates) {
    const found = file.projectFiles.get(normalizePath(candidate));
    if (found) {
      return found;
    }
  }
  return null;
}

/**
 * The path of a file, with the slashes of every platform.
 *
 * The compiler writes the paths of the files it read with the slashes of the
 * platform and in the case of the file system, so the paths are brought to
 * one shape before they are compared: the model and the compiler have to
 * talk about the same file.
 */
function normalizePath(filePath) {
  const resolved = path.resolve(filePath).replace(/\\/g, '/');
  return process.platform === 'win32' ? resolved.toLowerCase() : resolved;
}

// ---------------------------------------------------------------------------
// The imports that nothing uses
// ---------------------------------------------------------------------------

/**
 * Records the imports of every file that nothing in the file uses.
 *
 * An import binds a name; the file uses it when the name is mentioned
 * somewhere outside the import statements. The text of the file is read
 * rather than its syntax tree, because a name that is only mentioned in a
 * comment still counts as used - that is what a reader of the file expects,
 * and what the compiler of the language says.
 *
 * A namespace import binds names that cannot be enumerated, so it is never
 * reported.
 *
 * The imports belong to the type that owns the file: the one whose name is
 * the name of the file, or the first one the file declares. A file that
 * declares no type has nowhere to put the fact, so it says nothing.
 */
function recordUnusedImports(ctx) {
  for (const file of ctx.files) {
    const owner = ownerOfFile(file);
    if (!owner) {
      continue;
    }
    const body = bodyWithoutImports(file);
    for (const name of boundNames(file)) {
      if (mentions(body, name) || owner.unusedImports.indexOf(name) >= 0) {
        continue;
      }
      owner.unusedImports.push(name);
    }
  }
}

/** The type that owns the imports of the file. */
function ownerOfFile(file) {
  const declared = file.declaredTypes;
  if (!declared || declared.length === 0) {
    return null;
  }
  const name = baseNameOf(file);
  for (const type of declared) {
    if (type.simpleName === name) {
      return type;
    }
  }
  return declared[0];
}

/** The name of the file, without its extension. */
function baseNameOf(file) {
  const name = path.basename(file.path);
  const dot = name.lastIndexOf('.');
  return dot < 0 ? name : name.substring(0, dot);
}

/**
 * The names the imports of the file bind.
 *
 * The name an import binds is the name the file mentions: the default
 * import of a module binds the name it is written with, a named import
 * binds the name it is written with in the file - "import { a as b }"
 * binds b - and an import without a clause binds nothing at all.
 */
function boundNames(file) {
  const names = [];
  for (const statement of file.sourceFile.statements) {
    if (!ts.isImportDeclaration(statement)) {
      continue;
    }
    const clause = statement.importClause;
    if (!clause) {
      continue;
    }
    if (clause.name) {
      names.push(clause.name.text);
    }
    const bindings = clause.namedBindings;
    if (!bindings || ts.isNamespaceImport(bindings)) {
      // A namespace import binds names that cannot be enumerated.
      continue;
    }
    for (const element of bindings.elements) {
      names.push(element.name.text);
    }
  }
  return names;
}

/**
 * The text of the file without its import statements.
 *
 * An import is left out as a whole, so that an import that is written on
 * more than one line leaves nothing of itself behind.
 */
function bodyWithoutImports(file) {
  const text = file.text;
  const ranges = [];
  for (const statement of file.sourceFile.statements) {
    if (ts.isImportDeclaration(statement)) {
      ranges.push([statement.getStart(file.sourceFile), statement.getEnd()]);
    }
  }
  ranges.sort(function (first, second) { return first[0] - second[0]; });
  const body = [];
  let at = 0;
  for (const range of ranges) {
    if (range[0] > at) {
      body.push(text.substring(at, range[0]));
    }
    if (range[1] > at) {
      at = range[1];
    }
  }
  body.push(text.substring(at));
  return body.join('');
}

/** Whether the text mentions the name as a whole word. */
function mentions(body, name) {
  return new RegExp('\\b' + escapeRegExp(name) + '\\b').test(body);
}

/** The name, with the characters of a regular expression escaped. */
function escapeRegExp(name) {
  return name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

// ---------------------------------------------------------------------------
// The packages
// ---------------------------------------------------------------------------

/**
 * The packages of the model.
 *
 * A directory is a package, the same way it is in C and in C++. The source
 * root itself is a package as well, and it carries the files that are not in
 * a directory of their own.
 */
function buildPackages(ctx) {
  registerPackage(ctx, ROOT_PACKAGE, ROOT_PACKAGE, null, 0);
  for (const file of ctx.files) {
    const relative = path.relative(ctx.root, path.dirname(file.path)).replace(/\\/g, '/');
    const segments = (relative === '' || relative === '.')
      ? [] : relative.split('/').filter(function (segment) { return segment.length > 0; });
    let parent = ROOT_PACKAGE;
    let fqn = '';
    let depth = 1;
    for (const segment of segments) {
      fqn = fqn === '' ? segment : fqn + '.' + segment;
      registerPackage(ctx, fqn, segment, parent, depth);
      parent = fqn;
      depth++;
    }
    file.packageFqn = parent;
    const pkg = ctx.packages.get(parent);
    if (pkg && !pkg.sourceFile) {
      pkg.sourceFile = file.path;
    }
  }
}

/**
 * The packages that a package imports.
 *
 * <p>An import is a dependency of the module that writes it on the module
 * it names, whether the body of the module calls a member of it or not. A
 * module that nobody calls and that holds no member of its own states no
 * relation, so the package graph that follows the relations alone does not
 * see it: the imports are read as well.
 */
function buildPackageImports(ctx) {
  for (const file of ctx.files) {
    const from = ctx.packages.get(file.packageFqn);
    if (!from) {
      continue;
    }
    for (const modulePath of file.importedModules) {
      const target = ctx.byPath.get(modulePath);
      if (!target) {
        continue;
      }
      const to = ctx.packages.get(target.packageFqn);
      if (!to || to === from) {
        continue;
      }
      if (from.imports.indexOf(to.fqn) < 0) {
        from.imports.push(to.fqn);
      }
    }
  }
}

function registerPackage(ctx, fqn, simpleName, parent, depth) {
  if (ctx.packages.has(fqn)) {
    return ctx.packages.get(fqn);
  }
  const pkg = {
    fqn: fqn,
    simpleName: simpleName,
    kind: 'DIRECTORY',
    parent: parent,
    sourceFile: null,
    startLine: -1,
    endLine: -1,
    depth: depth,
    attributes: [],
    members: [],
    imports: [],
  };
  ctx.packages.set(fqn, pkg);
  return pkg;
}

// ---------------------------------------------------------------------------
// The types
// ---------------------------------------------------------------------------

/**
 * Whether the declaration is a component of ArkTS.
 *
 * The compiler of ArkTS has a node of its own for it: the keyword "struct"
 * is parsed into a StructDeclaration, with the decorators of the language
 * and the members of the component attached to it.
 */
function isStruct(node) {
  return node.kind === ts.SyntaxKind.StructDeclaration;
}

/**
 * The names that the file hands out with an export statement.
 *
 * A type that carries the export modifier is exported. A type that is
 * exported at the bottom of the file with `export { Name }` carries no
 * modifier at all, and the statement is the only place where the
 * exposure shows.
 */
function exportedNames(statements) {
  const names = new Set();
  for (const statement of statements) {
    if (ts.isExportDeclaration(statement) && !statement.moduleSpecifier) {
      const clause = statement.exportClause;
      if (clause && clause.elements) {
        for (const specifier of clause.elements) {
          // `export { Name as Other }` hands out Name under the name Other.
          const local = specifier.propertyName || specifier.name;
          if (local && ts.isIdentifier(local)) {
            names.add(local.text);
          }
        }
      }
    } else if (ts.isExportAssignment(statement) && ts.isIdentifier(statement.expression)) {
      names.add(statement.expression.text);
    }
  }
  return names;
}
/** Registers the types, their attributes and their members. */
function collectTypes(ctx) {
  for (const file of ctx.files) {
    file.exportedNames = exportedNames(file.sourceFile.statements);
    collectStatements(ctx, file, file.sourceFile.statements, file.packageFqn, '');
  }
}

function collectStatements(ctx, file, statements, packageFqn, namespacePrefix) {
  for (const statement of statements) {
    if (isStruct(statement)) {
      if (statement.name) {
        addType(ctx, file, statement, 'STRUCT', packageFqn, namespacePrefix);
      }
    } else if (ts.isClassDeclaration(statement)) {
      if (statement.name) {
        addType(ctx, file, statement, 'CLASS', packageFqn, namespacePrefix);
      }
    } else if (ts.isInterfaceDeclaration(statement)) {
      addType(ctx, file, statement, 'INTERFACE', packageFqn, namespacePrefix);
    } else if (ts.isEnumDeclaration(statement)) {
      addType(ctx, file, statement, 'ENUM', packageFqn, namespacePrefix);
    } else if (ts.isTypeAliasDeclaration(statement)) {
      addAlias(ctx, file, statement, packageFqn, namespacePrefix);
    } else if (ts.isModuleDeclaration(statement)) {
      const body = statement.body;
      if (body && ts.isModuleBlock(body)) {
        const name = moduleName(statement);
        const prefix = namespacePrefix === '' ? name : namespacePrefix + '.' + name;
        collectStatements(ctx, file, body.statements, packageFqn, prefix);
      }
    } else if (ts.isFunctionDeclaration(statement)) {
      if (statement.name) {
        addPackageMember(ctx, file, statement, packageFqn, statement.name.text, null);
      }
    } else if (ts.isVariableStatement(statement)) {
      for (const declaration of statement.declarationList.declarations) {
        if (!ts.isIdentifier(declaration.name)) {
          // A destructuring binds several names, and every one of them is a
          // name of its own: the declaration of a pair of names is not one
          // name but two.
          for (const binding of boundElements(declaration.name)) {
            addPackageAttribute(ctx, file, declaration, packageFqn, binding);
          }
          continue;
        }
        if (declaration.initializer
            && (ts.isArrowFunction(declaration.initializer) || ts.isFunctionExpression(declaration.initializer))) {
          addPackageMember(ctx, file, declaration.initializer, packageFqn, declaration.name.text, declaration);
        } else {
          addPackageAttribute(ctx, file, declaration, packageFqn);
        }
      }
    }
  }
}

/**
 * The names that a binding pattern binds.
 *
 * <p>A destructuring binds several names, and a name that is nested in
 * another pattern binds a name as well: the pattern of `const { a: { b } }`
 * binds one name, and the pattern of `const { a, b }` binds two.
 *
 * @param pattern the pattern
 * @return the binding elements whose name is a name of its own
 */
function boundElements(pattern) {
  const elements = [];
  if (!pattern) {
    return elements;
  }
  if (!ts.isObjectBindingPattern(pattern) && !ts.isArrayBindingPattern(pattern)) {
    return elements;
  }
  for (const element of pattern.elements) {
    if (!ts.isBindingElement(element)) {
      continue;
    }
    if (ts.isIdentifier(element.name)) {
      elements.push(element);
      continue;
    }
    for (const nested of boundElements(element.name)) {
      elements.push(nested);
    }
  }
  return elements;
}

/** The name of a namespace, which may be a string or a path. */
function moduleName(statement) {
  if (ts.isIdentifier(statement.name)) {
    return statement.name.text;
  }
  if (ts.isStringLiteral(statement.name)) {
    return statement.name.text;
  }
  return '';
}

function addType(ctx, file, node, kind, packageFqn, namespacePrefix) {
  const simpleName = node.name.text;
  const fqn = namespacePrefix === ''
    ? packageFqn + '.' + simpleName
    : packageFqn + '.' + namespacePrefix + '.' + simpleName;
  if (ctx.types.has(fqn)) {
    process.stderr.write('[arkts warning] ' + file.path + ': the type ' + fqn
      + ' is declared twice and was kept once\n');
    return;
  }
  const decorators = decoratorNames(node, file);
  const type = {
    fqn: fqn,
    simpleName: simpleName,
    kind: kind,
    isAbstract: kind === 'INTERFACE' || hasModifier(node, ts.SyntaxKind.AbstractKeyword),
    // The export statement says that the type is exposed to the other
    // modules. Only the frontend can know it, so it is a fact of the
    // model. The modifier is one way of exporting a type; an
    // `export { Name }` statement at the bottom of the file is the other.
    exported: hasModifier(node, ts.SyntaxKind.ExportKeyword)
        || (file.exportedNames ? file.exportedNames.has(simpleName) : false),
    packageFqn: packageFqn,
    sourceFile: file.path,
    startLine: lineOf(file, node.getStart(file.sourceFile)),
    endLine: lineOf(file, node.getEnd()),
    supertypeNames: [],
    supertypes: [],
    attributes: [],
    members: [],
    decorators: decorators,
    isComponent: isComponent(decorators),
    unusedImports: [],
    node: node,
    file: file,
  };
  ctx.types.set(fqn, type);
  // The types of a file, in the order the file declares them. The imports of
  // a file belong to one of them, and this list is the one that says which.
  file.declaredTypes.push(type);
  // The compiler finds a type by the file it was declared in and by the
  // name it was declared under. The model knows the qualified name of every
  // type it holds, so the two are put together once and for all.
  ctx.typeByDeclaration.set(normalizePath(file.path) + '::' + simpleName, fqn);

  for (const clause of node.heritageClauses || []) {
    for (const heritage of clause.types) {
      type.supertypeNames.push({
        name: heritage.expression.getText(file.sourceFile),
        node: heritage.expression,
      });
    }
  }

  if (kind === 'ENUM') {
    for (const member of node.members) {
      if (isSynthetic(member)) {
        continue;
      }
      addAttribute(ctx, file, type, member, member.name.text, false);
    }
    return;
  }

  for (const member of node.members) {
    collectMember(ctx, file, type, member);
  }
}

/**
 * Registers a type alias.
 *
 * <p>An alias is a name that the code gives to a type. When the alias writes
 * the type out - an object type with its properties - the alias is the name
 * of that type, and the type is a structure whose properties are its
 * attributes. When the alias stands for a type that is named somewhere else -
 * a class, an interface, another alias - the alias is expanded into that
 * type, the way a typedef of C is expanded, and it does not make a second
 * type of the same thing.
 *
 * <p>The name of the alias is a name of a type of the project in either
 * case: an import of it is an import of a type, and a reference to it is
 * resolved.
 */
/**
 * Registers a type alias.
 *
 * <p>An alias is a name that the code gives to a type. An alias that writes
 * the type out - an object type, a union, a collection, a mapped type -
 * names a type that the project holds nowhere else, and the alias is the
 * name of that type. An alias that names a type by its name stands for
 * that type, and it is expanded into it, the way a typedef of C is
 * expanded, and it does not make a second type of the same thing.
 *
 * <p>The name of the alias is a name of a type of the project in either
 * case: an import of it is an import of a type, and a reference to it is
 * resolved.
 */
function addAlias(ctx, file, node, packageFqn, namespacePrefix) {
  if (!aliasNamesAType(node)) {
    // The alias stands for a type that is named elsewhere, and it is
    // expanded into that type.
    return;
  }
  const simpleName = node.name.text;
  const fqn = namespacePrefix === ''
    ? packageFqn + '.' + simpleName
    : packageFqn + '.' + namespacePrefix + '.' + simpleName;
  if (ctx.types.has(fqn)) {
    process.stderr.write('[arkts warning] ' + file.path + ': the type ' + fqn
      + ' is declared twice and was kept once\n');
    return;
  }
  const type = {
    fqn: fqn,
    simpleName: simpleName,
    kind: 'STRUCT',
    isAbstract: false,
    exported: hasModifier(node, ts.SyntaxKind.ExportKeyword)
        || (file.exportedNames ? file.exportedNames.has(simpleName) : false),
    packageFqn: packageFqn,
    sourceFile: file.path,
    startLine: lineOf(file, node.getStart(file.sourceFile)),
    endLine: lineOf(file, node.getEnd()),
    supertypeNames: [],
    supertypes: [],
    attributes: [],
    members: [],
    decorators: decoratorNames(node, file),
    isComponent: false,
    unusedImports: [],
    namespacePrefix: namespacePrefix,
    node: node,
    file: file,
  };
  ctx.types.set(fqn, type);
  // The types of a file, in the order the file declares them. The imports of
  // a file belong to one of them, and this list is the one that says which.
  file.declaredTypes.push(type);
  // The compiler finds a type by the file it was declared in and by the
  // name it was declared under, and an alias is declared under a name as
  // well.
  ctx.typeByDeclaration.set(normalizePath(file.path) + '::' + simpleName, fqn);
  if (ts.isTypeLiteralNode(node.type)) {
    // The properties of the shape are the attributes of the type.
    for (const member of node.type.members) {
      collectMember(ctx, file, type, member);
    }
    return;
  }
  // The type is made of other types: the members of a union, the types of
  // an intersection, the type of a collection. They are the attributes of
  // the type, because the model holds the parts of a type nowhere else.
  for (const candidate of typeReferenceCandidates(file, node.type)) {
    if (candidate.keyword) {
      continue;
    }
    addAliasAttribute(ctx, file, type, candidate);
  }
}

/**
 * Whether the alias names a type of its own.
 *
 * <p>An alias that names a type by its name - a class, an interface,
 * another alias, a type of the language or a type of a library - stands
 * for that type, and it is expanded into it.
 *
 * <p>An alias that writes the type out names a type that the project holds
 * nowhere else, and the alias is the name of that type.
 */
function aliasNamesAType(node) {
  const target = node.type;
  if (KEYWORD_TYPES.has(target.kind)) {
    // A type of the language is a type of the language and not of the
    // project.
    return false;
  }
  if (ts.isTypeReferenceNode(target) && !(target.typeArguments || []).length) {
    // The alias names a type by its name, and that type has a name of its
    // own.
    return false;
  }
  return true;
}

/**
 * The attribute that holds one of the types an alias is made of.
 *
 * <p>The attribute is not written in the source: it is one of the types the
 * alias stands for, and the name of the type is the name of the attribute.
 */
function addAliasAttribute(ctx, file, type, candidate) {
  const fqn = type.fqn + '.' + candidate.name;
  if (ctx.attributes.has(fqn)) {
    return;
  }
  const line = lineOfNode(file, candidate.node);
  const attribute = {
    fqn: fqn,
    simpleName: candidate.name,
    ownerFqn: type.fqn,
    packageFqn: type.packageFqn,
    sourceFile: file.path,
    startLine: line,
    endLine: line,
    isStatic: false,
    typeName: candidate.name,
    typeNode: candidate.node,
    typeFqn: null,
    accessors: [],
    visibility: VISIBILITY_PUBLIC,
    decorators: decoratorNames(candidate.node, file),
    file: file,
    node: candidate.node,
  };
  ctx.attributes.set(fqn, attribute);
  type.attributes.push(attribute);
}

function collectMember(ctx, file, type, member) {
  // The compiler adds a constructor of its own to a component: the one that
  // the language writes for it. It is not in the source, so it is not in the
  // model either.
  if (isSynthetic(member)) {
    return;
  }
  // The access level is written on the declaration of the member, even when
  // the member is the function that a property holds.
  const visibility = visibilityOf(member);
  if (ts.isPropertyDeclaration(member)) {
    if (member.initializer
        && (ts.isArrowFunction(member.initializer) || ts.isFunctionExpression(member.initializer))) {
      // A property that holds a function is a method of the type.
      addMember(ctx, file, type, member.initializer, propertyName(member.name), {
        isStatic: hasModifier(member, ts.SyntaxKind.StaticKeyword),
        visibility: visibility,
        isAccessor: false,
        isConstructor: false,
      });
    } else {
      addAttribute(ctx, file, type, member, propertyName(member.name),
        hasModifier(member, ts.SyntaxKind.StaticKeyword));
    }
    return;
  }
  if (ts.isMethodDeclaration(member)) {
    addMember(ctx, file, type, member, propertyName(member.name), {
      isStatic: hasModifier(member, ts.SyntaxKind.StaticKeyword),
      visibility: visibility,
      isAccessor: false,
      isConstructor: false,
    });
    return;
  }
  if (ts.isConstructorDeclaration(member)) {
    addMember(ctx, file, type, member, 'constructor', {
      isStatic: false,
      visibility: visibility,
      isAccessor: false,
      isConstructor: true,
    });
    for (const parameter of member.parameters) {
      if (isParameterProperty(parameter)) {
        addAttribute(ctx, file, type, parameter, parameter.name.text, false);
      }
    }
    return;
  }
  if (ts.isGetAccessorDeclaration(member)) {
    // An accessor keeps the name of the property it serves. A getter and a
    // setter of the same property are told apart by the number of their
    // parameters, and the flag says that they are accessors.
    addMember(ctx, file, type, member, propertyName(member.name), {
      isStatic: hasModifier(member, ts.SyntaxKind.StaticKeyword),
      visibility: visibility,
      isAccessor: true,
      isConstructor: false,
    });
    return;
  }
  if (ts.isSetAccessorDeclaration(member)) {
    addMember(ctx, file, type, member, propertyName(member.name), {
      isStatic: hasModifier(member, ts.SyntaxKind.StaticKeyword),
      visibility: visibility,
      isAccessor: true,
      isConstructor: false,
    });
    return;
  }
  if (ts.isPropertySignature(member)) {
    addAttribute(ctx, file, type, member, propertyName(member.name), false);
    return;
  }
  if (ts.isMethodSignature(member)) {
    addMember(ctx, file, type, member, propertyName(member.name), {
      isStatic: false,
      visibility: visibility,
      isAccessor: false,
      isConstructor: false,
    });
  }
}

/**
 * Whether the member is one that the compiler made up.
 *
 * The compiler of ArkTS gives a component a constructor of its own, and the
 * node of it stands for no text at all. A declaration that is not in the
 * source is not in the model.
 */
function isSynthetic(node) {
  return node.end === node.pos;
}

/** Whether a parameter of a constructor declares a property of the type. */
function isParameterProperty(parameter) {
  const modifiers = parameter.modifiers || [];
  for (const modifier of modifiers) {
    if (modifier.kind === ts.SyntaxKind.PublicKeyword
        || modifier.kind === ts.SyntaxKind.PrivateKeyword
        || modifier.kind === ts.SyntaxKind.ProtectedKeyword
        || modifier.kind === ts.SyntaxKind.ReadonlyKeyword) {
      return true;
    }
  }
  return false;
}

/** The name of a property, whatever shape it was written in. */
function propertyName(name) {
  if (!name) {
    return null;
  }
  if (ts.isIdentifier(name) || ts.isStringLiteral(name) || ts.isNumericLiteral(name)) {
    return name.text;
  }
  return null;
}

function addAttribute(ctx, file, type, node, name, isStatic) {
  if (!name) {
    return;
  }
  const fqn = type.fqn + '.' + name;
  if (ctx.attributes.has(fqn)) {
    return;
  }
  const attribute = {
    fqn: fqn,
    simpleName: name,
    ownerFqn: type.fqn,
    packageFqn: type.packageFqn,
    sourceFile: file.path,
    startLine: lineOf(file, node.getStart(file.sourceFile)),
    endLine: lineOf(file, node.getEnd()),
    isStatic: !!isStatic,
    typeName: annotationText(file, node.type),
    typeNode: node.type || null,
    typeFqn: null,
    accessors: [],
    visibility: visibilityOf(node),
    decorators: decoratorNames(node, file),
    file: file,
    node: node,
  };
  ctx.attributes.set(fqn, attribute);
  type.attributes.push(attribute);
}

function addMember(ctx, file, type, node, name, options) {
  if (!name) {
    return;
  }
  const parameters = node.parameters || [];
  const arity = parameters.length;
  const fqn = type.fqn + '.' + name + '(' + arity + ')';
  if (ctx.members.has(fqn)) {
    process.stderr.write('[arkts warning] ' + file.path + ': the member ' + fqn
      + ' is declared twice and was kept once\n');
    return;
  }
  const startLine = lineOf(file, node.getStart(file.sourceFile));
  const endLine = lineOf(file, node.getEnd());
  const visibility = options.visibility || VISIBILITY_PUBLIC;
  const member = {
    fqn: fqn,
    simpleName: name,
    ownerFqn: type.fqn,
    packageFqn: type.packageFqn,
    sourceFile: file.path,
    startLine: startLine,
    endLine: endLine,
    complexity: 1,
    loc: Math.max(endLine - startLine + 1, 0),
    nloc: 0,
    maxNesting: 0,
    isConstructor: !!options.isConstructor,
    isStatic: !!options.isStatic,
    visibility: visibility,
    isPublic: visibility === VISIBILITY_PUBLIC,
    isAccessor: !!options.isAccessor,
    parameterTypes: [],
    dataAccesses: [],
    globalAccesses: [],
    calledMethods: [],
    calledTypes: [],
    referencedTypes: [],
    callChains: [],
    sourceLineHashes: [],
    decorators: decoratorNames(node, file),
    node: node,
    file: file,
    type: type,
    parameters: parameters,
    arity: arity,
    returnTypeFqn: null,
  };
  ctx.members.set(fqn, member);
  type.members.push(member);
  member.nloc = codeLines(file, startLine, endLine).length;
  if (node.body) {
    const measured = measure(node.body, 0, { complexity: 1, maxDepth: 0 });
    member.complexity = measured.complexity;
    member.maxNesting = measured.maxDepth;
  }
  member.sourceLineHashes = sourceLineHashes(file, startLine, endLine);
}

/** A function of a file that belongs to no type. */
function addPackageMember(ctx, file, node, packageFqn, name, declaration) {
  const pkg = ctx.packages.get(packageFqn);
  if (!pkg) {
    return;
  }
  const parameters = node.parameters || [];
  const arity = parameters.length;
  const fqn = packageFqn + '.' + name + '(' + arity + ')';
  if (ctx.members.has(fqn)) {
    process.stderr.write('[arkts warning] ' + file.path + ': the function ' + fqn
      + ' is declared twice and was kept once\n');
    return;
  }
  const startLine = lineOf(file, node.getStart(file.sourceFile));
  const endLine = lineOf(file, node.getEnd());
  const visibility = visibilityOf(node);
  const member = {
    fqn: fqn,
    simpleName: name,
    ownerFqn: null,
    packageFqn: packageFqn,
    sourceFile: file.path,
    startLine: startLine,
    endLine: endLine,
    complexity: 1,
    loc: Math.max(endLine - startLine + 1, 0),
    nloc: 0,
    maxNesting: 0,
    isConstructor: false,
    isStatic: true,
    visibility: visibility,
    isPublic: visibility === VISIBILITY_PUBLIC,
    isAccessor: false,
    parameterTypes: [],
    dataAccesses: [],
    globalAccesses: [],
    calledMethods: [],
    calledTypes: [],
    referencedTypes: [],
    callChains: [],
    sourceLineHashes: [],
    decorators: [],
    node: node,
    file: file,
    type: null,
    parameters: parameters,
    arity: arity,
    returnTypeFqn: null,
  };
  ctx.members.set(fqn, member);
  pkg.members.push(member);
  member.nloc = codeLines(file, startLine, endLine).length;
  if (node.body) {
    const measured = measure(node.body, 0, { complexity: 1, maxDepth: 0 });
    member.complexity = measured.complexity;
    member.maxNesting = measured.maxDepth;
  }
  member.sourceLineHashes = sourceLineHashes(file, startLine, endLine);
}

/**
 * A variable of a file that belongs to no type.
 *
 * <p>A destructuring binds several names, and the binding says which name
 * it is: the declaration of a pair of names is not one name but two, and
 * each of them is a variable of its own.
 */
function addPackageAttribute(ctx, file, declaration, packageFqn, binding) {
  const pkg = ctx.packages.get(packageFqn);
  if (!pkg) {
    return;
  }
  const nameNode = binding ? binding.name : declaration.name;
  const name = nameNode.text;
  const fqn = packageFqn + '.' + name;
  if (ctx.attributes.has(fqn)) {
    return;
  }
  const attribute = {
    fqn: fqn,
    simpleName: name,
    ownerFqn: null,
    packageFqn: packageFqn,
    sourceFile: file.path,
    startLine: lineOf(file, declaration.getStart(file.sourceFile)),
    endLine: lineOf(file, declaration.getEnd()),
    isStatic: true,
    typeName: binding ? '' : annotationText(file, declaration.type),
    typeNode: binding ? null : (declaration.type || null),
    typeFqn: null,
    accessors: [],
    visibility: visibilityOf(declaration),
    decorators: [],
    file: file,
    // The node of a name that a destructuring binds is the binding and not
    // the declaration: the compiler asks about the binding and knows the
    // type of the name.
    node: binding ? binding : declaration,
  };
  ctx.attributes.set(fqn, attribute);
  pkg.attributes.push(attribute);
}

// ---------------------------------------------------------------------------
// The compiler
// ---------------------------------------------------------------------------

/**
 * The type checker of the compiler.
 *
 * The program is built over the files of the project with the very same
 * syntax trees the model is read from, so that the type of a node is the
 * type of the node the model knows. The libraries of the language are part
 * of the program as well: without them the compiler knows nothing about the
 * language and every type of the project falls back to "any".
 */
function createChecker(ctx) {
  const options = ctx.options;
  const host = ts.createCompilerHost(options, true);
  const read = host.getSourceFile.bind(host);
  host.getSourceFile = function (fileName, languageVersion, onError, fresh) {
    const parsed = ctx.byPath.get(normalizePath(fileName));
    if (parsed) {
      return parsed.sourceFile;
    }
    return read(fileName, languageVersion, onError, fresh);
  };
  host.writeFile = function () {
    return;
  };
  host.getCurrentDirectory = function () {
    return ctx.root;
  };
  const library = ts.getDefaultLibFilePath(options);
  if (!fs.existsSync(library)) {
    // Without the libraries of the language the compiler knows nothing
    // about the language, and every type of the project falls back to
    // "any". The run continues, but the model holds no type of the
    // project, and the reason is worth saying.
    process.stderr.write('[arkts warning] the libraries of the language are missing ('
      + library + '): every type of the project falls back to "any"' + String.fromCharCode(10));
  }
  const program = ts.createProgram(ctx.files.map(function (file) {
    return file.path;
  }), options, host);
  return program.getTypeChecker();
}

/**
 * The type of a node, as the compiler sees it.
 *
 * The compiler throws when it is asked about a node it does not know, and a
 * node it does not know is a node without a type.
 */
function typeAt(checker, node) {
  try {
    return checker.getTypeAtLocation(node);
  } catch (error) {
    return null;
  }
}

/**
 * The qualified name of a type of the project.
 *
 * The name is found through the declaration of the type: the compiler knows
 * the file a type was declared in and the name it was declared under, and
 * the model knows the qualified name of every type it holds. A type that
 * the project does not hold - a type of a library, or a type that is not
 * there at all - has no qualified name, and none is guessed for it.
 */
function fqnOfType(ctx, checker, type) {
  if (!type) {
    return null;
  }
  const symbols = [];
  if (type.getSymbol) {
    symbols.push(type.getSymbol());
  }
  if (type.aliasSymbol) {
    symbols.push(type.aliasSymbol);
  }
  for (const symbol of symbols) {
    const found = fqnOfSymbol(ctx, checker, symbol);
    if (found) {
      return found;
    }
  }
  return null;
}

/** The qualified name of the type a symbol stands for. */
function fqnOfSymbol(ctx, checker, symbol) {
  if (!symbol) {
    return null;
  }
  const declarations = symbol.declarations || [];
  for (const declaration of declarations) {
    const source = declaration.getSourceFile ? declaration.getSourceFile() : null;
    if (!source) {
      continue;
    }
    const key = normalizePath(source.fileName) + '::' + symbol.getName();
    const fqn = ctx.typeByDeclaration.get(key);
    if (fqn) {
      return fqn;
    }
  }
  if ((symbol.flags & ts.SymbolFlags.Alias) !== 0 && checker.getAliasedSymbol) {
    const target = checker.getAliasedSymbol(symbol);
    if (target && target !== symbol) {
      return fqnOfSymbol(ctx, checker, target);
    }
  }
  return null;
}

/**
 * The type of the elements of a sequence, when the project holds it.
 *
 * The compiler knows the type of the elements of an array, either as the
 * type of its index or as its type arguments. A type of the project that
 * hides behind an array is still a type of the project.
 */
function elementTypeOfChecker(ctx, checker, type) {
  if (!type) {
    return null;
  }
  let element = null;
  try {
    element = checker.getIndexTypeOfType(type, ts.IndexKind.Number);
  } catch (error) {
    element = null;
  }
  if (!element && checker.getTypeArguments) {
    let typeArguments = null;
    try {
      typeArguments = checker.getTypeArguments(type);
    } catch (error) {
      typeArguments = null;
    }
    if (typeArguments && typeArguments.length > 0) {
      element = typeArguments[0];
    }
  }
  if (!element || element === type) {
    return null;
  }
  return fqnOfType(ctx, checker, element);
}

/**
 * The qualified name of the type a reference names.
 *
 * The compiler is asked about the node of the reference itself, so that a
 * name is resolved the way the compiler resolves it and not the way a name
 * happens to be written.
 */
function resolveCandidate(ctx, checker, candidate) {
  if (!candidate || candidate.keyword || !candidate.node) {
    return null;
  }
  return fqnOfType(ctx, checker, typeAt(checker, candidate.node));
}

// ---------------------------------------------------------------------------
// The names of the types
// ---------------------------------------------------------------------------

/**
 * Resolves the names the sources use into the qualified names of the model.
 *
 * A name that the project does not hold stays as it was written, so that a
 * report can still show what was not found.
 */
function resolveTypeNames(ctx) {
  const checker = ctx.checker;
  for (const type of ctx.types.values()) {
    type.supertypes = [];
    for (const supertype of type.supertypeNames) {
      const resolved = resolveCandidate(ctx, checker, supertype);
      if (!resolved && isForeignName(ctx, checker, supertype.node)) {
        // The compiler knows the name, and the type it names belongs to a
        // library: a type of a library is not part of the model, and its
        // absence from the model is not a gap in it.
        continue;
      }
      referenceType(ctx, REFERENCE_INHERIT, type.file, supertype.name, resolved,
          lineOfNode(type.file, supertype.node));
      if (resolved && resolved !== type.fqn) {
        type.supertypes.push(resolved);
      }
    }
    for (const attribute of type.attributes) {
      attribute.typeFqn = null;
      attribute.typeFqn = attributeType(ctx, checker, attribute);
    }
  }
  for (const pkg of ctx.packages.values()) {
    for (const attribute of pkg.attributes) {
      attribute.typeFqn = null;
      attribute.typeFqn = attributeType(ctx, checker, attribute);
    }
  }
  for (const member of ctx.members.values()) {
    for (const parameter of member.parameters) {
      const resolved = resolvedTypeNames(ctx, checker, member.file, parameter.type);
      member.parameterTypes.push(resolved.length > 0
          ? resolved[0]
          : rawTypeName(member.file, parameter.type));
      // Every type the annotation names is a coupling of the member, and
      // not only the first one: a box of orders couples the member to the
      // box and to the order as well.
      for (const found of resolved) {
        if (found !== member.ownerFqn) {
          addReferenced(member, found);
        }
      }
    }
    const returned = resolvedTypeNames(ctx, checker, member.file, member.node.type);
    member.returnTypeFqn = null;
    member.returnTypeFqn = returned.length > 0 ? returned[0] : null;
    for (const found of returned) {
      if (found !== member.ownerFqn) {
        addReferenced(member, found);
      }
    }
  }
}

/**
 * The qualified name of the type of an attribute.
 *
 * An ArkTS source states the type of an attribute in an annotation, and the
 * annotation is read the way it always was.
 */
function attributeType(ctx, checker, attribute) {
  if (attribute.node && ts.isBindingElement(attribute.node)) {
    // The compiler knows the type of every name that a destructuring binds,
    // and it is the only one that knows it: the annotation of the
    // declaration is the type of the object that is taken apart.
    const type = typeAt(checker, attribute.node);
    const resolved = fqnOfType(ctx, checker, type);
    referenceType(ctx, REFERENCE_TYPE, attribute.file,
        resolved ? simpleNameOf(resolved) : typeNameOf(type), resolved,
        lineOfNode(attribute.file, attribute.node));
    return resolved;
  }
  const resolved = resolvedTypeNames(ctx, checker, attribute.file, attribute.typeNode);
  return resolved.length > 0 ? resolved[0] : null;
}

/**
 * The types that an annotation names, and that the project holds.
 *
 * A generic type names more than one type: Box<Order> names the box and the
 * order it holds. Every one of them is a coupling of the member that uses
 * the annotation, and not only the first one.
 */
function resolvedTypeNames(ctx, checker, file, typeNode) {
  const resolved = [];
  for (const candidate of typeReferenceCandidates(file, typeNode)) {
    const found = resolveCandidate(ctx, checker, candidate);
    referenceType(ctx, REFERENCE_TYPE, file, candidate.name, found,
        lineOfNode(file, candidate.node));
    if (found) {
      resolved.push(found);
    }
  }
  return resolved;
}

/**
 * The name of a type, as the compiler reports it.
 *
 * @param type the type
 * @return the name of the type
 */
function typeNameOf(type) {
  if (!type) {
    return '';
  }
  const symbol = (type.getSymbol && type.getSymbol()) || type.aliasSymbol;
  return symbol ? symbol.getName() : '';
}

/**
 * The name of a type as it was written, when the project does not hold it.
 *
 * The name of a type that comes from a library is still worth showing, but
 * it is not a type of the model.
 */
function rawTypeName(file, typeNode) {
  const candidates = typeReferenceCandidates(file, typeNode);
  return candidates.length > 0 ? candidates[0].name : '';
}

/** The text of a type annotation, without the parts that are not a name. */
function annotationText(file, typeNode) {
  if (!typeNode) {
    return null;
  }
  const candidates = typeReferenceCandidates(file, typeNode);
  return candidates.length > 0 ? candidates[0].name : null;
}

/**
 * The names of the types that a type annotation mentions.
 *
 * A name of a primitive type is a keyword of the language and not a
 * reference, but it is still the name of a type, and a report wants to show
 * it. Every name comes with the node that carries it, because the compiler
 * is asked about that node and not about the name.
 */
function typeReferenceCandidates(file, typeNode) {
  const candidates = [];
  if (!typeNode) {
    return candidates;
  }
  const visit = function (node) {
    if (ts.isTypeReferenceNode(node)) {
      candidates.push({
        name: node.typeName.getText(file.sourceFile),
        node: node,
        keyword: false,
      });
    } else if (KEYWORD_TYPES.has(node.kind)) {
      candidates.push({
        name: ts.SyntaxKind[node.kind].replace(/Keyword$/, '').toLowerCase(),
        node: node,
        keyword: true,
      });
    }
    ts.forEachChild(node, visit);
  };
  visit(typeNode);
  return candidates;
}

// ---------------------------------------------------------------------------
// The accessors
// ---------------------------------------------------------------------------

/**
 * Marks the members that are accessors of the state of their own type.
 *
 * Three shapes are recognised: the getter and setter pair, and a method that
 * carries the name of an attribute of its type and takes no argument. A
 * getter only counts when the type really holds the state, otherwise it is a
 * derived value and not access to existing state.
 */
function markAccessors(ctx) {
  for (const type of ctx.types.values()) {
    for (const member of type.members) {
      if (member.isAccessor) {
        continue;
      }
      if (accessorAttribute(ctx, type.fqn, member.simpleName, member.parameters.length)) {
        member.isAccessor = true;
      }
    }
  }
}

/**
 * The attribute that an accessor of a type reaches, when there is one.
 *
 * The attribute may be inherited: the data of a type is the data of the
 * types it inherits from, and a method that reads the state of a base class
 * reads the state of its own type as well.
 */
function accessorAttribute(ctx, providerFqn, name, arity) {
  if (!ctx.types.has(providerFqn)) {
    return null;
  }
  if (arity === 0) {
    const direct = findAttribute(ctx, providerFqn, name);
    if (direct) {
      return direct;
    }
  }
  const getter = /^get([A-Z][A-Za-z0-9]*)$/.exec(name);
  if (getter && arity === 0) {
    const found = findAttribute(ctx, providerFqn, decapitalize(getter[1]));
    if (found) {
      return found;
    }
  }
  const setter = /^set([A-Z][A-Za-z0-9]*)$/.exec(name);
  if (setter && arity === 1) {
    const found = findAttribute(ctx, providerFqn, decapitalize(setter[1]));
    if (found) {
      return found;
    }
  }
  return null;
}

/**
 * The attribute of a type, or of one of the types it inherits from.
 *
 * The chain of the base classes is walked the way the model holds it, and a
 * type that is met twice is met once.
 */
function findAttribute(ctx, typeFqn, name) {
  const seen = new Set();
  const stack = [typeFqn];
  while (stack.length > 0) {
    const current = stack.pop();
    if (!current || seen.has(current)) {
      continue;
    }
    seen.add(current);
    const type = ctx.types.get(current);
    if (!type) {
      continue;
    }
    for (const attribute of type.attributes) {
      if (attribute.simpleName === name) {
        return attribute;
      }
    }
    for (const supertype of type.supertypes) {
      stack.push(supertype);
    }
  }
  return null;
}

/**
 * The accessor of a type that a name reaches, when there is one.
 *
 * An accessor is a member of its type, and the flag is what tells it apart
 * from the other members. The accessor may be inherited: a getter of a base
 * class serves the property of the type that inherits from it as well.
 */
function findAccessor(ctx, typeFqn, name, arity) {
  const seen = new Set();
  const stack = [typeFqn];
  while (stack.length > 0) {
    const current = stack.pop();
    if (!current || seen.has(current)) {
      continue;
    }
    seen.add(current);
    const type = ctx.types.get(current);
    if (!type) {
      continue;
    }
    for (const member of type.members) {
      if (member.isAccessor && member.simpleName === name && member.arity === arity) {
        return member;
      }
    }
    for (const supertype of type.supertypes) {
      stack.push(supertype);
    }
  }
  return null;
}

function decapitalize(text) {
  return text.length === 0 ? text : text.charAt(0).toLowerCase() + text.substring(1);
}

// ---------------------------------------------------------------------------
// The bodies
// ---------------------------------------------------------------------------

/**
 * Reads the bodies of the members.
 *
 * The bodies are read once, and everything the model needs out of them is
 * collected at the same time: the calls, the data accesses, the types they
 * name and the chains of calls they make.
 */
function analyseMembers(ctx) {
  const checker = ctx.checker;
  for (const member of ctx.members.values()) {
    if (member.node.body) {
      walkBody(ctx, checker, member);
    }
    if (member.returnTypeFqn) {
      addReferenced(member, member.returnTypeFqn);
    }
  }
}

function walkBody(ctx, checker, member) {
  const file = member.file;
  const callees = new Set();
  const visit = function (node) {
    if (ts.isNewExpression(node)) {
      const name = node.expression.getText(file.sourceFile);
      const resolved = fqnOfType(ctx, checker, typeAt(checker, node));
      referenceType(ctx, REFERENCE_TYPE, file, name, resolved, lineOfNode(file, node));
      if (resolved) {
        addReferenced(member, resolved);
      }
    }
    if (ts.isAsExpression(node)) {
      for (const candidate of typeReferenceCandidates(file, node.type)) {
        const resolved = resolveCandidate(ctx, checker, candidate);
        referenceType(ctx, REFERENCE_TYPE, file, candidate.name, resolved,
            lineOfNode(file, candidate.node));
        if (resolved) {
          addReferenced(member, resolved);
        }
      }
    }
    if (isUiDescription(node)) {
      // The tree of the user interface: the builder is called and the
      // tree follows it in a block.
      handleCall(ctx, checker, member, node);
    }
    if (ts.isCallExpression(node)) {
      if (ts.isPropertyAccessExpression(node.expression)) {
        callees.add(node.expression);
      }
      handleCall(ctx, checker, member, node);
      const chain = chainOf(node);
      if (chain.length > 1 && !isInnerCall(node)) {
        member.callChains.push(chain);
      }
    }
    if (ts.isPropertyAccessExpression(node) && !callees.has(node)) {
      handleAccess(ctx, checker, member, node);
    }
    ts.forEachChild(node, visit);
  };
  ts.forEachChild(member.node.body, visit);
}

/**
 * A call that a member makes.
 *
 * The target is looked up in the model itself, so that an edge is only drawn
 * when it points at a member that really exists.
 *
 * The call is counted as well: it is an attempt to bind a name to a member
 * of the model, and the attempt is counted whether it succeeded or not.
 */
function handleCall(ctx, checker, member, call) {
  const callee = call.expression;
  let name = null;
  let owner = null;
  let ownerIsSequence = false;
  if (ts.isIdentifier(callee)) {
    name = callee.text;
  } else if (ts.isPropertyAccessExpression(callee)) {
    name = callee.name.text;
    const provider = providerOfExpression(ctx, checker, member, callee.expression);
    owner = provider.fqn;
    ownerIsSequence = provider.viaElement;
  } else {
    return;
  }
  const arity = call.arguments ? call.arguments.length : 0;
  const target = findCallTarget(ctx, member, owner, name, arity);
  const line = lineOfNode(member.file, call);
  if (!target) {
    // The name was looked for in the model and was not found. It counts
    // only when the frontend can tell that the name belongs to the
    // project: the owner of the call is a type of the project, or the
    // project declares the name itself.
    if (owner && !ownerIsSequence) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, false, line, true);
    } else if (!owner && ts.isIdentifier(callee) && isProjectName(ctx, checker, callee)) {
      // The name is one the project declares. It may be a type of the
      // project: a component of the interface is used by writing its name,
      // and such a use is a reference to that type and not a call of a
      // member that the model does not hold.
      const built = constructedType(ctx, checker, callee);
      if (built) {
        referenceType(ctx, REFERENCE_TYPE, member.file, name, built, line, true);
        addReferenced(member, built);
      } else {
        referenceType(ctx, REFERENCE_CALL, member.file, name, false, line, true);
      }
    } else if (!owner && ts.isIdentifier(callee) && isArkUiBuilder(ctx, checker, callee, name)) {
      // The call is a call of a builder of the framework of the user
      // interface. The builder enters the model as a free function of the
      // package that calls it, and the call is counted as a call of it.
      const builder = builderMember(ctx, member, name, arity, line);
      if (builder) {
        referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
        member.calledMethods.push(builder.fqn);
      }
    }
    return;
  }
  referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
  member.calledMethods.push(target.fqn);
  if (target.ownerFqn) {
    member.calledTypes.push(target.ownerFqn);
    if (target.ownerFqn !== member.ownerFqn) {
      addReferenced(member, target.ownerFqn);
    }
  }
  const attribute = accessorAttribute(ctx, target.ownerFqn, target.simpleName, target.arity);
  if (attribute) {
    addDataAccess(member, attribute.ownerFqn, attribute.simpleName, true);
  }
}

/**
 * The type of the project that a call without a receiver builds.
 *
 * A component of the interface of ArkUI is used by writing its name, and a
 * class of ArkTS may be built without the keyword new. The name stands for
 * a type of the project, and the use of it is a reference to that type and
 * not a call of a member that the model does not hold.
 */
function constructedType(ctx, checker, node) {
  const resolved = resolveCandidate(ctx, checker, { node: node, keyword: false });
  if (resolved && ctx.types.has(resolved)) {
    return resolved;
  }
  return null;
}

/**
 * Whether a call is a call of a builder of the user interface.
 *
 * A builder is a function of the framework of ArkUI, and the project calls
 * it without a receiver: Column() { Text('x') } is the way a component
 * writes the tree of its interface. The framework is not part of the
 * project, so the compiler does not know these names and the frontend has
 * to know them itself.
 *
 * The name is told apart by the list of the builders and by the fact that
 * the compiler binds it to nothing: a name the project declares itself, or
 * a name a parameter or a local variable carries, is a name of the project
 * and not a name of the framework.
 */
function isArkUiBuilder(ctx, checker, node, name) {
  if (!ARKUI_BUILDERS.has(name)) {
    return false;
  }
  const symbol = symbolOf(checker, node);
  if (!symbol) {
    // The compiler knows nothing about the name: it belongs to the
    // framework and to nothing else.
    return true;
  }
  const declarations = symbol.declarations || [];
  for (const declaration of declarations) {
    const source = declaration.getSourceFile ? declaration.getSourceFile() : null;
    if (source && ctx.byPath.has(normalizePath(source.fileName))) {
      // The project declares the name itself - a variable, a parameter,
      // a type or a function of it: the project wins over the framework.
      return false;
    }
  }
  // A name of a library is a name of the framework as well: the compiler
  // binds Text to the interface of the DOM, and the builder of the user
  // interface carries the same name.
  return true;
}

/**
 * Whether a node is the description of a component of the user interface.
 *
 * ArkUI writes the tree of an interface in a way of its own: the builder
 * is called and the tree follows it in a block, as in Column() { Text('x') }.
 * The compiler of ArkTS reads such a call as a node of its own and not as a
 * call, so the frontend has to tell it apart: the name of the node is the
 * name of the kind in the compiler.
 */
function isUiDescription(node) {
  return ts.SyntaxKind[node.kind] === 'EtsComponentExpression';
}

/**
 * The member of the model that stands for a builder of ArkUI.
 *
 * The builder belongs to the framework and to no type of the project, so
 * the model holds it as a free function of the package that calls it: the
 * package writes the tree of the user interface, and the tree is a part of
 * the code of the package. The member has no lines of its own, for the
 * builder is written by nobody.
 *
 * A builder is one member of a package, whatever the number of arguments
 * the calls of it use: the tree is the same tree.
 */
function builderMember(ctx, member, name, arity, line) {
  const key = member.packageFqn + ' ' + name;
  const known = ctx.builders.get(key);
  if (known) {
    return known;
  }
  const fqn = member.packageFqn + '.' + name + '(' + arity + ')';
  if (ctx.members.has(fqn)) {
    // The project declares a function of that name itself: the project
    // wins over the framework.
    return null;
  }
  const builder = {
    fqn: fqn,
    simpleName: name,
    ownerFqn: null,
    packageFqn: member.packageFqn,
    sourceFile: member.file.path,
    startLine: line,
    endLine: line,
    complexity: 1,
    loc: 0,
    nloc: 0,
    maxNesting: 0,
    isConstructor: false,
    isStatic: true,
    visibility: VISIBILITY_PUBLIC,
    isPublic: true,
    isAccessor: false,
    parameterTypes: [],
    dataAccesses: [],
    globalAccesses: [],
    calledMethods: [],
    calledTypes: [],
    referencedTypes: [],
    callChains: [],
    sourceLineHashes: [],
    decorators: [],
    node: null,
    file: member.file,
    type: null,
    parameters: [],
    arity: arity,
    returnTypeFqn: null,
  };
  ctx.builders.set(key, builder);
  return builder;
}

/**
 * Puts the builders of ArkUI into the model.
 *
 * The builders are found while the bodies are read, and they are put into
 * the model afterwards: the phases that walk the members of the model read
 * the body of every member, and a builder has no body.
 */
function registerBuilders(ctx) {
  for (const builder of ctx.builders.values()) {
    const pkg = ctx.packages.get(builder.packageFqn);
    if (!pkg) {
      continue;
    }
    if (ctx.members.has(builder.fqn)) {
      // The project declares a function of that name itself: the project
      // wins over the framework.
      continue;
    }
    ctx.members.set(builder.fqn, builder);
    pkg.members.push(builder);
  }
}

/**
 * The member a call points at.
 *
 * The name and the number of arguments have to match a member that the model
 * holds. When several members share a name, the one with the same number of
 * parameters is the one that is meant.
 */
/**
 * The member a name reaches in a type, or in one of the types it inherits from.
 *
 * A member may be inherited: the name of a member of a base class reaches it
 * from the class that derives from it. The chain of the base classes is
 * walked the way the model holds it, and a type that is met twice is met
 * once.
 */
function findMemberInHierarchy(ctx, typeFqn, name, arity) {
  const seen = new Set();
  const stack = [typeFqn];
  while (stack.length > 0) {
    const current = stack.pop();
    if (!current || seen.has(current)) {
      continue;
    }
    seen.add(current);
    const type = ctx.types.get(current);
    if (!type) {
      continue;
    }
    const candidates = type.members.filter(function (candidate) {
      return candidate.simpleName === name && !candidate.isConstructor;
    });
    const found = pickByArity(candidates, arity);
    if (found) {
      return found;
    }
    for (const supertype of type.supertypes) {
      stack.push(supertype);
    }
  }
  return null;
}
function findCallTarget(ctx, member, owner, name, arity) {
  if (owner) {
    const found = findMemberInHierarchy(ctx, owner, name, arity);
    if (found) {
      return found;
    }
  }
  const inPackage = ctx.packages.get(member.packageFqn);
  if (inPackage) {
    const candidates = inPackage.members.filter(function (candidate) {
      return candidate.simpleName === name;
    });
    const found = pickByArity(candidates, arity);
    if (found) {
      return found;
    }
  }
  const everywhere = [];
  ctx.members.forEach(function (candidate) {
    if (candidate.ownerFqn === null && candidate.simpleName === name) {
      everywhere.push(candidate);
    }
  });
  return pickByArity(everywhere, arity);
}

function pickByArity(candidates, arity) {
  if (candidates.length === 0) {
    return null;
  }
  for (const candidate of candidates) {
    if (candidate.arity === arity) {
      return candidate;
    }
  }
  return candidates.length === 1 ? candidates[0] : null;
}

/**
 * A read of the data of a type.
 *
 * The attribute may be inherited, and then the type that declares it is the
 * one that holds the data: the model points at the attribute it really has.
 *
 * The read is counted as well: it is an attempt to bind a name to an
 * attribute of the model, and the attempt is counted whether it succeeded
 * or not.
 */
function handleAccess(ctx, checker, member, access) {
  const name = access.name.text;
  const provider = providerOfExpression(ctx, checker, member, access.expression);
  if (!provider.fqn) {
    // The owner of the name is not a type of the project, so the frontend
    // never looked for the name in it.
    return;
  }
  const attribute = findAttribute(ctx, provider.fqn, name);
  const line = lineOfNode(member.file, access);
  if (!attribute) {
    // The name is not a field of the type. It may be an accessor of it: a
    // getter or a setter is a member of the type, and a name that reaches
    // the property it serves reaches the accessor.
    const accessor = findAccessor(ctx, provider.fqn, name, isWrite(access) ? 1 : 0);
    if (accessor) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
      member.calledMethods.push(accessor.fqn);
      if (accessor.ownerFqn) {
        member.calledTypes.push(accessor.ownerFqn);
        if (accessor.ownerFqn !== member.ownerFqn) {
          addReferenced(member, accessor.ownerFqn);
        }
      }
      return;
    }
    // The name was looked for in the model and was not found. When the
    // owner is only known as far as the elements of a sequence go, the
    // name may belong to the sequence itself and not to the project, so
    // nothing is counted then.
    if (!provider.viaElement) {
      referenceType(ctx, REFERENCE_FIELD, member.file, name, false, line, true);
    }
    return;
  }
  referenceType(ctx, REFERENCE_FIELD, member.file, name, true, line, true);
  addDataAccess(member, attribute.ownerFqn, attribute.simpleName, false);
}

/**
 * Whether the access is the target of an assignment.
 *
 * A name that is written to reaches the setter of the property, and a name
 * that is read reaches the getter of it.
 */
function isWrite(access) {
  const parent = access.parent;
  if (!parent || !ts.isBinaryExpression(parent)) {
    return false;
  }
  return parent.operatorToken.kind === ts.SyntaxKind.EqualsToken && parent.left === access;
}

/**
 * Records a read of the data of a type.
 *
 * The same attribute read twice is one access, because the metrics count the
 * attributes a member reaches and not the number of the reads.
 */
function addDataAccess(member, provider, attribute, viaAccessor) {
  for (const access of member.dataAccesses) {
    if (access.provider === provider && access.attribute === attribute) {
      return;
    }
  }
  member.dataAccesses.push({
    provider: provider,
    attribute: attribute,
    viaAccessor: viaAccessor,
  });
}

/**
 * The type of an expression, and how it was found.
 *
 * The compiler is asked: it knows the types of the parameters, of the local
 * variables, of the properties and of the results of the calls, and it knows
 * them for the reasons of the language and not for the shape of a name. An
 * expression whose type cannot be read is left alone: guessing would invent
 * couplings that the code does not have.
 *
 * A sequence is not a type of the project, but the elements of it may be.
 * The owner of a name that is read on a sequence is then known as far as the
 * elements go, and the flag says so: such a name may belong to the sequence
 * itself and not to the project.
 */
function providerOfExpression(ctx, checker, member, expression) {
  if (!expression) {
    return { fqn: null, viaElement: false };
  }
  if (ts.isThis(expression)) {
    return { fqn: member.ownerFqn, viaElement: false };
  }
  const type = typeAt(checker, expression);
  if (!type) {
    return { fqn: null, viaElement: false };
  }
  const fqn = fqnOfType(ctx, checker, type);
  if (fqn) {
    return { fqn: fqn, viaElement: false };
  }
  // An array is not a type of the project, but the elements of it may be.
  return { fqn: elementTypeOfChecker(ctx, checker, type), viaElement: true };
}

/**
 * The type of an expression.
 */
function typeOfExpression(ctx, checker, member, expression) {
  return providerOfExpression(ctx, checker, member, expression).fqn;
}

/**
 * Whether a name is one that the project declares.
 *
 * A name that the compiler does not know may be a builtin of the language,
 * and a name that a parameter or a local variable carries is not a member
 * of the model. Only the name of a declaration of the project is a name
 * that the frontend looked for in the model.
 */
function isProjectName(ctx, checker, node) {
  const symbol = symbolOf(checker, node);
  if (!symbol) {
    return false;
  }
  const declarations = symbol.declarations || [];
  if (declarations.length === 0) {
    return false;
  }
  let inProject = false;
  for (const declaration of declarations) {
    if (ts.isParameter(declaration) || ts.isVariableDeclaration(declaration)) {
      return false;
    }
    const source = declaration.getSourceFile ? declaration.getSourceFile() : null;
    if (source && ctx.byPath.has(normalizePath(source.fileName))) {
      inProject = true;
    }
  }
  return inProject;
}

/**
 * Whether a name stands for something that is not part of the project.
 *
 * The compiler knows the name and binds it to a declaration, and the
 * declaration is not in a file of the project: the name stands for a type of
 * a library. A name that the compiler does not know is not one of them, and
 * a name that the project declares is not one of them either.
 */
function isForeignName(ctx, checker, node) {
  const symbol = symbolOf(checker, node);
  if (!symbol) {
    return false;
  }
  const declarations = symbol.declarations || [];
  if (declarations.length === 0) {
    return false;
  }
  for (const declaration of declarations) {
    const source = declaration.getSourceFile ? declaration.getSourceFile() : null;
    if (source && ctx.byPath.has(normalizePath(source.fileName))) {
      return false;
    }
  }
  return true;
}
/**
 * The symbol a name stands for.
 *
 * A name that is imported is an alias: the symbol of the alias stands in the
 * file that imports, and the symbol it points at is where the name is
 * really declared.
 */
function symbolOf(checker, node) {
  let symbol = null;
  try {
    symbol = checker.getSymbolAtLocation(node);
  } catch (error) {
    return null;
  }
  if (!symbol) {
    return null;
  }
  if ((symbol.flags & ts.SymbolFlags.Alias) !== 0 && checker.getAliasedSymbol) {
    try {
      const target = checker.getAliasedSymbol(symbol);
      if (target && target !== symbol) {
        return target;
      }
    } catch (error) {
      // The alias cannot be followed, so the symbol is taken as it is.
    }
  }
  return symbol;
}

/**
 * The chain of calls that a call belongs to.
 *
 * A chain is a call on the result of another call, as in a().b().c(), and a
 * call that walks through the properties of an object, as in a.b.c(). Every
 * link of the chain is a name of its own, and the receiver of the chain is
 * not one of them.
 */
function chainOf(call) {
  const names = [];
  let current = call;
  while (current) {
    if (ts.isCallExpression(current)) {
      const callee = current.expression;
      if (ts.isPropertyAccessExpression(callee)) {
        names.unshift(callee.name.text);
        current = callee.expression;
        continue;
      }
      if (ts.isIdentifier(callee)) {
        names.unshift(callee.text);
      }
      break;
    }
    if (ts.isPropertyAccessExpression(current)) {
      // The chain goes further up when it meets a property that is not a
      // call: a.b.c() walks through two properties before it calls.
      names.unshift(current.name.text);
      current = current.expression;
      continue;
    }
    break;
  }
  return names;
}

/** Whether a call is the receiver of another call. */
function isInnerCall(call) {
  const parent = call.parent;
  if (!parent || !ts.isPropertyAccessExpression(parent)) {
    return false;
  }
  const grand = parent.parent;
  return !!grand && ts.isCallExpression(grand) && grand.expression === parent;
}

/**
 * Counts a reference that the sources name.
 *
 * A name of the project is a reference that could be resolved. A name of a
 * library is not a reference at all: the model of the project does not miss
 * it. A name that the project should hold and does not is a gap, and it is
 * counted as one.
 *
 * The kind of the reference is told apart, because the kinds are resolved in
 * different ways and they fail in different ways. The line is the line the
 * reference stands on, or zero when the script does not know it.
 *
 * The expected flag says that the frontend knows that the name belongs to
 * the project. Without it the name is expected when the file imports it
 * from a relative path, which is the rule for the names of types.
 */
function referenceType(ctx, kind, file, name, resolved, line, expected) {
  if (resolved) {
    countReference(ctx, kind, true);
    ctx.references.total++;
    return resolved;
  }
  const simple = simpleNameOf(name);
  if (!simple) {
    return null;
  }
  const wanted = expected === undefined || expected === null
    ? file.expectedTypes.has(simple)
    : expected;
  if (!wanted) {
    return null;
  }
  // The types of the language are not types of the project, and the name of
  // an attribute or of a method is not a name of a type at all.
  if (isTypeName(kind) && AMBIENT_TYPES.has(simple)) {
    return null;
  }
  countReference(ctx, kind, false);
  ctx.references.total++;
  ctx.references.unresolved++;
  ctx.references.unresolvedSamples.push({
    kind: kind,
    file: file.path,
    line: line || 0,
    symbol: name,
    reason: kind,
  });
  return null;
}

/**
 * Whether a kind of reference names a type.
 *
 * The types of the language are ambient, and the name of an attribute or of
 * a method is not a name of a type at all.
 */
function isTypeName(kind) {
  return kind === REFERENCE_TYPE || kind === REFERENCE_INHERIT;
}

/**
 * Counts one reference into the bucket of its kind.
 *
 * The bucket of a kind is made when the first reference of that kind is
 * counted, so that the kinds that were not looked for are not written out.
 */
function countReference(ctx, kind, resolved) {
  const counts = ctx.references.byKind.get(kind);
  const total = counts ? counts.total : 0;
  const found = counts ? counts.resolved : 0;
  const missed = counts ? counts.unresolved : 0;
  ctx.references.byKind.set(kind, {
    total: total + 1,
    resolved: resolved ? found + 1 : found,
    unresolved: resolved ? missed : missed + 1,
  });
}

/**
 * The references that were looked for, per kind, and the ones that were not
 * found.
 *
 * The two figures at the top are the sum over the kinds, because the
 * completeness of the model is told by them.
 */
function referenceDto(ctx) {
  const byKind = [];
  for (const kind of REFERENCE_KINDS) {
    const counts = ctx.references.byKind.get(kind);
    if (!counts) {
      continue;
    }
    byKind.push({
      kind: kind,
      total: counts.total,
      resolved: counts.resolved,
      unresolved: counts.unresolved,
    });
  }
  return {
    total: ctx.references.total,
    unresolved: ctx.references.unresolved,
    byKind: byKind,
    unresolvedSamples: ctx.references.unresolvedSamples,
  };
}

/**
 * The line a node stands on, or zero when the script does not know it.
 *
 * A line that is not known is written as zero and not guessed, so that a
 * report can tell that the position is not known.
 */
function lineOfNode(file, node) {
  if (!file || !node || !file.sourceFile) {
    return 0;
  }
  try {
    const start = node.getStart(file.sourceFile);
    if (start < 0) {
      return 0;
    }
    return lineOf(file, start);
  } catch (error) {
    return 0;
  }
}

/** The name of a type without the package it may live in. */
function simpleNameOf(name) {
  if (!name) {
    return '';
  }
  const parts = String(name).split('.');
  return parts[parts.length - 1];
}

function addReferenced(member, fqn) {
  if (fqn && member.referencedTypes.indexOf(fqn) < 0) {
    member.referencedTypes.push(fqn);
  }
}

// ---------------------------------------------------------------------------
// The global variables
// ---------------------------------------------------------------------------

/**
 * Records the global variables that the members read or write.
 *
 * A global variable is one that belongs to no type: it stands at file scope
 * in a package. The frontend is the one that reads the file and sees it, so
 * the frontend is the one that says who reads it. The globals of the whole
 * project are looked for, because a member may read a global of another
 * package.
 *
 * The name of a global has to stand in the body of the member as a whole
 * word, the way it has to in every language. A name that a local variable of
 * the member shadows belongs to the local variable and not to the global, and
 * a name that stands in a comment or in a literal is a mention of the name
 * and not of the variable.
 *
 * A name that an import binds to a global stands for that global, even when
 * the import binds it under another name.
 */
function recordGlobalAccesses(ctx) {
  const globals = globalsOfProject(ctx);
  if (globals.length === 0) {
    return;
  }
  const byName = new Map();
  const byFile = new Map();
  for (const global of globals) {
    if (!byName.has(global.simpleName)) {
      byName.set(global.simpleName, []);
    }
    byName.get(global.simpleName).push(global);
    const file = normalizePath(global.sourceFile);
    if (!byFile.has(file)) {
      byFile.set(file, []);
    }
    byFile.get(file).push(global);
  }
  for (const member of ctx.members.values()) {
    const mentioned = identifiersOf(bodyText(member.file, member.node.body));
    if (mentioned.size === 0) {
      continue;
    }
    // An import that binds a global binds it under the name of the import,
    // and that name may be another one. Such a name stands for the global
    // and for nothing else.
    const imported = importedGlobals(member.file, byFile);
    const shadowed = shadowedNames(member, imported);
    for (const name of mentioned) {
      if (shadowed.has(name)) {
        continue;
      }
      const bound = imported.get(name);
      if (bound) {
        for (const fqn of bound) {
          addGlobalAccess(ctx, member, fqn);
        }
        continue;
      }
      for (const global of byName.get(name) || []) {
        addGlobalAccess(ctx, member, global.fqn);
      }
    }
  }
}

/**
 * Records one access of a member to a global variable.
 *
 * The same global read twice is one access, because the measures count the
 * globals a member reaches and not the number of the reads.
 */
function addGlobalAccess(ctx, member, fqn) {
  if (member.globalAccesses.indexOf(fqn) >= 0) {
    return;
  }
  member.globalAccesses.push(fqn);
  countReference(ctx, REFERENCE_GLOBAL, true);
  ctx.references.total++;
}

/**
 * The global variables of the project: the fields that belong to no type.
 *
 * The name of one of them is the name of the file scope it stands in, and
 * the qualified name of one of them is the name of its package and its
 * name.
 */
function globalsOfProject(ctx) {
  const globals = [];
  for (const attribute of ctx.attributes.values()) {
    if (attribute.ownerFqn !== null) {
      continue;
    }
    globals.push({
      fqn: attribute.fqn,
      simpleName: attribute.simpleName,
      packageFqn: attribute.packageFqn,
      sourceFile: attribute.sourceFile,
    });
  }
  return globals;
}

/**
 * The text of a body of a member.
 */
function bodyText(file, body) {
  if (!body || !file) {
    return '';
  }
  try {
    const start = body.getStart(file.sourceFile);
    const end = body.getEnd();
    if (!(end > start)) {
      return '';
    }
    return file.text.substring(start, end);
  } catch (error) {
    return '';
  }
}

/**
 * The identifiers that a text holds, as whole words.
 *
 * The scanner of the compiler reads the text the way the compiler reads a
 * source: a name in a comment and a name in a literal are not names of the
 * code, and a name that is part of a longer name belongs to another
 * variable.
 */
function identifiersOf(text) {
  const found = new Set();
  if (!text) {
    return found;
  }
  try {
    const scanner = ts.createScanner(ts.ScriptTarget.Latest, true, ts.LanguageVariant.Standard, text);
    let token = scanner.scan();
    while (token !== ts.SyntaxKind.EndOfFileToken) {
      if (token === ts.SyntaxKind.Identifier) {
        found.add(scanner.getTokenText());
      }
      token = scanner.scan();
    }
    return found;
  } catch (error) {
    // the words of the text, when the compiler cannot read them
  }
  const pattern = /[\p{L}_$][\p{L}\p{Nd}_$]*/gu;
  let match = pattern.exec(text);
  while (match !== null) {
    found.add(match[0]);
    match = pattern.exec(text);
  }
  return found;
}

/**
 * The names that the member declares for itself.
 *
 * A local variable shadows a global of the same name: the name in the body
 * of the member then belongs to the local variable and not to the global.
 * The same holds for a name that an import binds to something else than a
 * global.
 */
function shadowedNames(member, imported) {
  const names = new Set();
  const add = function (name) {
    if (name) {
      names.add(name);
    }
  };
  const addBinding = function (name) {
    if (!name) {
      return;
    }
    if (ts.isIdentifier(name)) {
      add(name.text);
      return;
    }
    // a pattern of a destructuring declares a name for every name it holds
    const visit = function (node) {
      if (ts.isIdentifier(node)) {
        add(node.text);
        return;
      }
      ts.forEachChild(node, visit);
    };
    ts.forEachChild(name, visit);
  };
  for (const parameter of member.parameters || []) {
    addBinding(parameter.name);
  }
  const visit = function (node) {
    if (ts.isVariableDeclaration(node)) {
      addBinding(node.name);
    } else if (ts.isParameter(node)) {
      addBinding(node.name);
    } else if (ts.isFunctionDeclaration(node) && node.name) {
      add(node.name.text);
    } else if (ts.isClassDeclaration(node) && node.name) {
      add(node.name.text);
    }
    ts.forEachChild(node, visit);
  };
  if (member.node && member.node.body) {
    ts.forEachChild(member.node.body, visit);
  }
  // An import that binds a global binds the name of the global, and the
  // name stands for it. An import that binds anything else binds a name
  // that hides the globals of the other packages.
  for (const name of importedNames(member.file)) {
    if (!imported.has(name)) {
      add(name);
    }
  }
  return names;
}

/**
 * The global variables that the imports of a file bind, by the name they
 * bind them under.
 *
 * An import that binds a global of the project binds it under the name of
 * the import, and that name may be another one: "import { a as b }" binds
 * the global "a" under the name "b". An import that binds a type or a
 * function binds nothing here.
 */
function importedGlobals(file, byFile) {
  const bound = new Map();
  if (!file) {
    return bound;
  }
  for (const statement of file.sourceFile.statements) {
    if (!ts.isImportDeclaration(statement)) {
      continue;
    }
    const specifier = statement.moduleSpecifier;
    if (!ts.isStringLiteral(specifier)) {
      continue;
    }
    const target = resolveModule(file, specifier.text);
    if (!target) {
      continue;
    }
    const declared = byFile.get(normalizePath(target.path)) || [];
    const clause = statement.importClause;
    if (!clause) {
      continue;
    }
    const bindings = clause.namedBindings;
    if (!bindings || ts.isNamespaceImport(bindings)) {
      continue;
    }
    for (const element of bindings.elements) {
      const globalName = element.propertyName ? element.propertyName.text : element.name.text;
      for (const global of declared) {
        if (global.simpleName !== globalName) {
          continue;
        }
        if (!bound.has(element.name.text)) {
          bound.set(element.name.text, []);
        }
        const list = bound.get(element.name.text);
        if (list.indexOf(global.fqn) < 0) {
          list.push(global.fqn);
        }
      }
    }
  }
  return bound;
}

/**
 * The names that the imports of a file bind.
 *
 * The name an import binds is the name the file mentions: a named import
 * binds the name it is written with in the file, and "import { a as b }"
 * binds b.
 */
function importedNames(file) {
  const names = [];
  if (!file) {
    return names;
  }
  for (const statement of file.sourceFile.statements) {
    if (!ts.isImportDeclaration(statement)) {
      continue;
    }
    const clause = statement.importClause;
    if (!clause) {
      continue;
    }
    if (clause.name) {
      names.push(clause.name.text);
    }
    const bindings = clause.namedBindings;
    if (!bindings || ts.isNamespaceImport(bindings)) {
      continue;
    }
    for (const element of bindings.elements) {
      names.push(element.name.text);
    }
  }
  return names;
}

// ---------------------------------------------------------------------------
// The edges
// ---------------------------------------------------------------------------

/**
 * The five kinds of edges of the model.
 *
 * Every edge points at an entity that the model holds, because an edge to
 * something the model does not hold cannot be measured.
 */
function buildRelations(ctx) {
  for (const type of ctx.types.values()) {
    for (const supertype of type.supertypes) {
      ctx.relations.push({ kind: 'INHERIT', from: type.fqn, to: supertype });
    }
    for (const attribute of type.attributes) {
      if (attribute.typeFqn) {
        ctx.relations.push({ kind: 'REFER', from: type.fqn, to: attribute.typeFqn });
      }
    }
  }
  for (const member of ctx.members.values()) {
    for (const access of member.dataAccesses) {
      const fqn = access.provider + '.' + access.attribute;
      const attribute = ctx.attributes.get(fqn);
      if (!attribute) {
        continue;
      }
      ctx.relations.push({ kind: 'ACCESS', from: member.fqn, to: fqn });
      if (attribute.accessors.indexOf(member.fqn) < 0) {
        attribute.accessors.push(member.fqn);
      }
    }
    for (const global of member.globalAccesses) {
      ctx.relations.push({ kind: 'GLOBAL_ACCESS', from: member.fqn, to: global });
    }
    for (const called of member.calledMethods) {
      if (ctx.members.has(called)) {
        ctx.relations.push({ kind: 'CALL', from: member.fqn, to: called });
      }
    }
    for (const referenced of member.referencedTypes) {
      if (ctx.types.has(referenced)) {
        ctx.relations.push({ kind: 'REFER', from: member.fqn, to: referenced });
      }
    }
  }
}

// ---------------------------------------------------------------------------
// The size of the members
// ---------------------------------------------------------------------------

/**
 * The complexity and the depth of a body.
 *
 * The complexity is one plus the number of decision points, and the depth is
 * the deepest nesting of the control structures. The constructs that count
 * are the ones that introduce an alternative path.
 */
function measure(node, depth, state) {
  if (isNesting(node)) {
    depth++;
    if (depth > state.maxDepth) {
      state.maxDepth = depth;
    }
  }
  if (isDecision(node)) {
    state.complexity++;
  }
  ts.forEachChild(node, function (child) {
    measure(child, depth, state);
  });
  return state;
}

/**
 * Whether the node is a decision point.
 *
 * The decision points are the constructs that open an alternative path: a
 * branch, a loop, a case, a catch clause, the conditional expression and the
 * short-circuit operators.
 *
 * A "try" block is not a decision point of its own: the catch clauses beside
 * it are the alternatives to the block, so it is the catch that is counted
 * and not the try. A "switch" statement is not one either: its cases are the
 * decision points. This is the definition the metric definitions of this
 * repository write down, and the one the other frontends follow.
 */
function isDecision(node) {
  return ts.isIfStatement(node) || ts.isForStatement(node) || ts.isForInStatement(node)
    || ts.isForOfStatement(node) || ts.isWhileStatement(node) || ts.isDoStatement(node)
    || ts.isCatchClause(node) || ts.isCaseClause(node) || ts.isDefaultClause(node)
    || ts.isConditionalExpression(node)
    || (ts.isBinaryExpression(node) && isShortCircuit(node.operatorToken.kind))
    || isOptionalChain(node);
}

/**
 * Whether the node is an optional chain.
 *
 * <p>The optional chain stops the path when the receiver is null or
 * undefined: the call of `a?.b()` runs only when `a` is there, so it is an
 * alternative path of its own - the same kind of decision that the `??`
 * operator is, and the same kind that the other frontends count.
 *
 * @param node the node
 * @return whether the node carries the optional chain token
 */
function isOptionalChain(node) {
  if (ts.isPropertyAccessExpression(node) || ts.isElementAccessExpression(node)
      || ts.isCallExpression(node)) {
    return !!node.questionDotToken;
  }
  return false;
}

/**
 * Whether the node opens a level of nesting.
 *
 * A "switch" and a "try" open a level of nesting, for the body of the
 * switch and the body of the try are nested inside them, but they are not
 * decision points of their own.
 */
function isNesting(node) {
  return ts.isIfStatement(node) || ts.isForStatement(node) || ts.isForInStatement(node)
    || ts.isForOfStatement(node) || ts.isWhileStatement(node) || ts.isDoStatement(node)
    || ts.isSwitchStatement(node) || ts.isTryStatement(node);
}

function isShortCircuit(kind) {
  return kind === ts.SyntaxKind.AmpersandAmpersandToken
    || kind === ts.SyntaxKind.BarBarToken
    || kind === ts.SyntaxKind.QuestionQuestionToken;
}

/**
 * The lines of a range that carry code.
 *
 * A blank line does not count, and neither does a line that holds nothing
 * but a comment. A comment that follows code on the same line does not take
 * the line away.
 */
function codeLines(file, beginLine, endLine) {
  const texts = [];
  const last = Math.min(endLine, file.lines.length);
  for (let line = Math.max(beginLine, 1); line <= last; line++) {
    const text = lineText(file, line);
    if (text.trim() !== '') {
      texts.push(text);
    }
  }
  return texts;
}

/** The text of a line, with the comments of the line taken away. */
function lineText(file, lineNumber) {
  const start = file.lineStarts[lineNumber - 1];
  const end = lineNumber < file.lineStarts.length ? file.lineStarts[lineNumber] : file.text.length;
  const ranges = file.commentByLine.get(lineNumber);
  if (!ranges || ranges.length === 0) {
    return file.text.substring(start, end);
  }
  let out = '';
  let cursor = start;
  for (const range of ranges) {
    const from = Math.max(range[0], start);
    const to = Math.min(range[1], end);
    if (to <= from) {
      continue;
    }
    out += file.text.substring(cursor, from);
    cursor = to;
  }
  out += file.text.substring(cursor, end);
  return out;
}

/**
 * The normalised hashes of the lines of a body.
 *
 * Two lines that differ only in the names of their identifiers describe the
 * same computation, and a run of such lines that is written twice is a copy
 * and paste.
 */
function sourceLineHashes(file, beginLine, endLine) {
  const texts = codeLines(file, beginLine, endLine);
  if (texts.length > 0) {
    const last = texts[texts.length - 1].trim();
    if (last === '}' || last === '};' || last === '})') {
      texts.pop();
    }
  }
  const hashes = [];
  for (const text of texts) {
    const signature = signatureOf(text);
    if (signature !== '') {
      hashes.push(signature);
    }
  }
  return hashes;
}

/**
 * The signature of a line.
 *
 * Every identifier becomes an "i" and every literal becomes an "n", and the
 * punctuation is kept, because it carries the shape of the statement.
 */
function signatureOf(line) {
  let out = '';
  let index = 0;
  const length = line.length;
  while (index < length) {
    const character = line.charAt(index);
    if (/[A-Za-z_]/.test(character)) {
      const start = index;
      while (index < length && /[A-Za-z0-9_]/.test(line.charAt(index))) {
        index++;
      }
      out += 'i';
      if (index - start > 1) {
        out += String(index - start);
      }
    } else if (/[0-9]/.test(character)) {
      while (index < length && /[0-9]/.test(line.charAt(index))) {
        index++;
      }
      out += 'n';
    } else if (/\s/.test(character)) {
      index++;
    } else {
      out += character;
      index++;
    }
  }
  return out.toLowerCase();
}

// ---------------------------------------------------------------------------
// The shape of the model
// ---------------------------------------------------------------------------

function packageList(ctx) {
  const packages = Array.from(ctx.packages.values());
  packages.sort(function (a, b) {
    if (a.depth !== b.depth) {
      return a.depth - b.depth;
    }
    return a.fqn < b.fqn ? -1 : (a.fqn > b.fqn ? 1 : 0);
  });
  return packages.map(function (pkg) {
    return {
      fqn: pkg.fqn,
      simpleName: pkg.simpleName,
      kind: pkg.kind,
      parent: pkg.parent,
      sourceFile: pkg.sourceFile,
      startLine: pkg.startLine,
      endLine: pkg.endLine,
      attributes: pkg.attributes.map(attributeDto),
      members: pkg.members.map(memberDto),
      imports: pkg.imports,
    };
  });
}

function typeList(ctx) {
  return Array.from(ctx.types.values()).map(function (type) {
    return {
      fqn: type.fqn,
      simpleName: type.simpleName,
      kind: type.kind,
      isAbstract: type.isAbstract,
      exported: type.exported,
      packageFqn: type.packageFqn,
      sourceFile: type.sourceFile,
      startLine: type.startLine,
      endLine: type.endLine,
      supertypes: type.supertypes,
      attributes: type.attributes.map(attributeDto),
      members: type.members.map(memberDto),
      unusedImports: type.unusedImports,
    };
  });
}

function attributeDto(attribute) {
  return {
    fqn: attribute.fqn,
    simpleName: attribute.simpleName,
    ownerFqn: attribute.ownerFqn,
    packageFqn: attribute.packageFqn,
    sourceFile: attribute.sourceFile,
    startLine: attribute.startLine,
    endLine: attribute.endLine,
    isStatic: attribute.isStatic,
    typeFqn: attribute.typeFqn,
    accessors: attribute.accessors,
    visibility: attribute.visibility,
  };
}

function memberDto(member) {
  return {
    fqn: member.fqn,
    simpleName: member.simpleName,
    ownerFqn: member.ownerFqn,
    packageFqn: member.packageFqn,
    sourceFile: member.sourceFile,
    startLine: member.startLine,
    endLine: member.endLine,
    complexity: member.complexity,
    loc: member.loc,
    nloc: member.nloc,
    maxNesting: member.maxNesting,
    isConstructor: member.isConstructor,
    isStatic: member.isStatic,
    isPublic: member.isPublic,
    isAccessor: member.isAccessor,
    parameterTypes: member.parameterTypes,
    dataAccesses: member.dataAccesses,
    calledMethods: member.calledMethods,
    calledTypes: member.calledTypes,
    referencedTypes: member.referencedTypes,
    callChains: member.callChains,
    sourceLineHashes: member.sourceLineHashes,
    returnTypeFqn: member.returnTypeFqn,
    visibility: member.visibility,
  };
}

// ---------------------------------------------------------------------------
// The modifiers and the decorators
// ---------------------------------------------------------------------------

function hasModifier(node, kind) {
  const modifiers = node.modifiers || [];
  for (const modifier of modifiers) {
    if (modifier.kind === kind) {
      return true;
    }
  }
  return false;
}

/**
 * The visibility of a declaration.
 *
 * ArkTS states the access level of a declaration with a keyword, so the
 * keyword is read from the modifiers that the compiler reports. A
 * declaration that states no keyword is public, because that is the default
 * of the language: everything that is not marked otherwise can be reached
 * from anywhere.
 *
 * The decorators are not modifiers. A decorated declaration keeps the
 * visibility of the declaration it stands in front of.
 */
function visibilityOf(node) {
  if (!node) {
    return VISIBILITY_PUBLIC;
  }
  const flags = ts.getCombinedModifierFlags(node);
  if (flags & ts.ModifierFlags.Private) {
    return VISIBILITY_PRIVATE;
  }
  if (flags & ts.ModifierFlags.Protected) {
    return VISIBILITY_PROTECTED;
  }
  if (flags & ts.ModifierFlags.Public) {
    return VISIBILITY_PUBLIC;
  }
  // The default of ArkTS is a public declaration.
  return VISIBILITY_PUBLIC;
}

/**
 * The decorators of a declaration.
 *
 * The decorators of ArkTS belong to the language of the user interface, and
 * the compiler of ArkTS attaches them to the declaration they stand in front
 * of. They say what a declaration is for, and not what it is: a component
 * is a component because of @Component, and not because of the keyword that
 * follows it.
 *
 * A decorated declaration is a declaration of the model like any other, and
 * the decorators never hide the name, the modifiers or the type of it.
 */
function decoratorNames(node, file) {
  const decorators = node.decorators || [];
  const names = [];
  for (const decorator of decorators) {
    const expression = decorator.expression;
    let name = null;
    if (ts.isCallExpression(expression)) {
      name = expression.expression.getText(file.sourceFile);
    } else {
      name = expression.getText(file.sourceFile);
    }
    names.push(name);
    if (!ARKUI_DECORATORS.has(name)) {
      process.stderr.write('[arkts warning] ' + file.path + ': the decorator ' + name
        + ' is not one of the decorators of the language of the user interface'
        + String.fromCharCode(10));
    }
  }
  return names;
}

/**
 * Whether a type is a component of the user interface.
 *
 * A component is a struct that carries the decorator of the language of the
 * user interface, and a struct that carries none is an ordinary struct.
 */
function isComponent(decorators) {
  for (const name of decorators) {
    if (name === 'Component' || name === 'Entry' || name === 'Preview') {
      return true;
    }
  }
  return false;
}
