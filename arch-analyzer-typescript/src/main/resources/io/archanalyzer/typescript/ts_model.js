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
 * Reads a TypeScript project and writes the model of the architecture
 * analyzer.
 *
 * The analyzer is written in Java, but TypeScript has an authoritative parser
 * already: the compiler of Microsoft. This script uses it, so the facts the
 * analyzer works on are the facts the compiler sees and not the facts of a
 * hand written approximation.
 *
 * The script writes the model in the language-neutral form of the core. That
 * form is the contract between a frontend and the core: the Java frontend
 * reads it and never looks at TypeScript source itself. This is the whole
 * point of the design - the core knows the model, not the language, and the
 * language does not have to be the one the core is written in.
 *
 * Usage:
 *     node ts_model.js <source-root> <output.json> [excludes]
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
const ts = require('typescript');

/** The package that holds the files of the source root itself. */
const ROOT_PACKAGE = '_root';

/** The directories that hold no project code. */
const SKIPPED_DIRECTORIES = new Set([
  '.git', '.hg', '.svn', 'node_modules', 'dist', 'build', 'out', 'target',
  'coverage', '.idea', '.vscode', '.cache', '.next', '.nuxt', '.gradle',
  '__pycache__', '.venv', 'venv', '.tox', '.mypy_cache',
]);

/**
 * The types of the language itself.
 *
 * They belong to TypeScript and not to the model of a project, so a reference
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
  'Uint16Array', 'Int16Array', 'Uint32Array', 'Int32Array', 'Float32Array',
  'Float64Array', 'ArrayLike', 'Buffer', 'Console', 'Element', 'HTMLElement',
  'Event', 'EventTarget', 'NodeJS',
]);

/**
 * The properties that every object of the language has.
 *
 * They belong to the language and not to the model of a project, so a read
 * of one of them is not a gap in the model.
 */
const AMBIENT_ATTRIBUTES = new Set([
  'constructor',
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
 * The levels of visibility, as the contract of the core names them.
 */
const VISIBILITY_PUBLIC = 'PUBLIC';
const VISIBILITY_PROTECTED = 'PROTECTED';
const VISIBILITY_PACKAGE = 'PACKAGE';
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
 * The dialects of the language that the extractor reads.
 *
 * The two of them are one language with two spellings, so they share
 * everything but three things: the files that are sources, the way the
 * types are read and the name of the language in the model.
 *
 *   * TypeScript writes its types in the annotations of the language, so
 *     the annotations are read the way they always were.
 *   * JavaScript writes its types in the annotations of the compiler and in
 *     the values themselves, so the compiler is asked about the type of
 *     every declaration.
 *
 *   * TypeScript states the access level of a declaration with a keyword,
 *     and JavaScript states no access level at all.
 */
const MODES = {
  typescript: {
    language: 'typescript',
    suffixes: ['.ts', '.tsx'],
    asksTheCompiler: false,
    accessLevels: true,
  },
  javascript: {
    language: 'javascript',
    suffixes: ['.js', '.mjs', '.cjs', '.jsx'],
    asksTheCompiler: true,
    accessLevels: false,
  },
};

/**
 * The options of the compiler.
 *
 * The compiler is asked for the truth about the types and not for a program
 * to run: the model is written from what the compiler knows and nothing is
 * emitted. The libraries of the language belong to the program as well,
 * because a type of the language that is unknown is a type that is wrong.
 */
function compilerOptions(project) {
  const options = {
    allowJs: true,
    checkJs: true,
    target: ts.ScriptTarget.ES2020,
    module: ts.ModuleKind.CommonJS,
    moduleResolution: ts.ModuleResolutionKind.NodeJs,
    noEmit: true,
    skipLibCheck: true,
    strict: false,
  };
  if (project) {
    // The configuration of the project is the truth about the way its
    // imports are written: an import that names an alias of the "paths" is
    // an import of a file of the project, and the compiler has to know it
    // to resolve it.
    const declared = project.options;
    if (declared.baseUrl) {
      options.baseUrl = declared.baseUrl;
    }
    if (declared.paths) {
      options.paths = declared.paths;
    }
    // The JSX of the project: the way the elements of the markup are built
    // is a fact of the project and not of the reader.
    if (declared.jsx !== undefined) {
      options.jsx = declared.jsx;
    }
    if (declared.jsxFactory) {
      options.jsxFactory = declared.jsxFactory;
    }
    if (declared.jsxFragmentFactory) {
      options.jsxFragmentFactory = declared.jsxFragmentFactory;
    }
  }
  return options;
}

/**
 * The configuration of the project, read from its tsconfig.json.
 *
 * <p>A project of TypeScript declares the way its imports are written in a
 * file called "tsconfig.json": the directory they start from and the
 * aliases that map a name onto a directory of the project. The compiler
 * reads that file, so the script reads it as well: an import that names an
 * alias is an import of a file of the project, and the model has to know it
 * to draw the edge.
 *
 * <p>The file is looked for in the root of the analysis and above it, the
 * way the compiler of TypeScript looks for it. A project without one keeps
 * the defaults, which is what the script used before.
 */
function readProjectConfig(root) {
  const file = findConfigFile(root);
  if (!file) {
    return null;
  }
  try {
    const read = ts.readConfigFile(file, ts.sys.readFile);
    if (read.error || !read.config) {
      reportConfigProblem(file, read.error);
      return null;
    }
    const parsed = ts.parseJsonConfigFileContent(read.config, configHost(),
      path.dirname(file), undefined, file);
    if (!parsed || !parsed.options) {
      return null;
    }
    return { file: file, options: parsed.options };
  } catch (error) {
    reportConfigProblem(file, error.message);
    return null;
  }
}

/**
 * The host that reads the configuration.
 *
 * <p>The files of the project are collected by the script itself, so the
 * host is asked for no file at all: the configuration is read for its
 * options and for nothing else.
 */
function configHost() {
  return {
    useCaseSensitiveFileNames: ts.sys.useCaseSensitiveFileNames,
    readDirectory: function () {
      return [];
    },
    fileExists: ts.sys.fileExists,
    readFile: ts.sys.readFile,
  };
}

/** The tsconfig.json that belongs to a directory: the nearest one above it. */
function findConfigFile(root) {
  let directory = path.resolve(root);
  for (;;) {
    const candidate = path.join(directory, 'tsconfig.json');
    if (fs.existsSync(candidate)) {
      return candidate;
    }
    const parent = path.dirname(directory);
    if (parent === directory) {
      return null;
    }
    directory = parent;
  }
}

/** Says that the configuration of the project cannot be read. */
function reportConfigProblem(file, error) {
  const reason = error && error.messageText ? error.messageText : String(error);
  process.stderr.write('[typescript warning] the configuration of the project cannot be read ('
    + file + '): ' + reason + '\n');
}

// ---------------------------------------------------------------------------
// The entry point
// ---------------------------------------------------------------------------

function main(argv) {
  if (argv.length < 2) {
    process.stderr.write('usage: ts_model.js <source-root> <output.json> [excludes]\n');
    return 2;
  }
  const root = path.resolve(argv[0]);
  const output = path.resolve(argv[1]);
  const excludes = readExcludes(argv);
  const mode = readMode(argv);
  const project = readProjectConfig(root);
  const model = buildModel(root, excludes, mode, project);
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
 * The dialect that is read.
 *
 * The mode is the fourth argument of the command line, or the environment
 * variable, and the command line wins. A mode that is not known is reported
 * and the reading goes on with TypeScript, which is the dialect the script
 * was written for.
 */
function readMode(argv) {
  const candidates = [];
  if (argv.length > 3 && argv[3]) {
    candidates.push(argv[3]);
  }
  if (process.env.ARCHANALYZER_MODE) {
    candidates.push(process.env.ARCHANALYZER_MODE);
  }
  for (const candidate of candidates) {
    const name = String(candidate).trim().toLowerCase();
    if (MODES[name]) {
      return name;
    }
    process.stderr.write('[typescript warning] the mode ' + candidate + ' is not known. The modes are: '
      + Object.keys(MODES).join(', ') + String.fromCharCode(10));
  }
  return 'typescript';
}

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
      process.stderr.write('[typescript warning] the excludes are not readable: '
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
function buildModel(root, excludes, mode, project) {
  const dialect = MODES[mode];
  const files = collectFiles(root, excludes, dialect.suffixes).map(function (file) {
    return parseFile(file);
  });
  const byPath = new Map();
  for (const file of files) {
    byPath.set(normalizePath(file.path), file);
  }
  for (const file of files) {
    file.projectFiles = byPath;
    file.projectConfig = project;
    file.suffixes = dialect.suffixes;
    collectImports(file);
  }
  const ctx = {
    root: root,
    files: files,
    byPath: byPath,
    dialect: dialect,
    options: compilerOptions(project),
    packages: new Map(),
    types: new Map(),
    typeByDeclaration: new Map(),
    attributes: new Map(),
    members: new Map(),
    globals: new Map(),
    globalNames: new Set(),
    callSiteTypes: new Map(),
    moduleFunctions: new Map(),
    derivedTypes: new Map(),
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
  indexDerivedTypes(ctx);
  markAccessors(ctx);
  analyseMembers(ctx);
  recordGlobalAccesses(ctx);
  buildRelations(ctx);

  return {
    // The version of the model contract of the core. The script writes the
    // facts of version 5 (the packages a package imports), so it declares it.
    version: 5,
    name: dialect.language + '-analysis',
    language: dialect.language,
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

/** Every source file of the dialect under the root, in a stable order. */
function collectFiles(root, excludes, suffixes) {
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
        if (!isSourceFile(entry.name, suffixes) || isExcluded(full, excludes)) {
          continue;
        }
        found.push(full);
      }
    }
  };
  walk(root);
  return found;
}

/** Whether the file is a source of the dialect. The declarations are not. */
function isSourceFile(name, suffixes) {
  const lower = name.toLowerCase();
  if (lower.endsWith('.d.ts')) {
    return false;
  }
  return suffixes.some(function (suffix) {
    return lower.endsWith(suffix);
  });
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

/** Reads a file and parses it with the compiler of TypeScript. */
function parseFile(file) {
  let text = '';
  try {
    text = fs.readFileSync(file, 'utf8');
  } catch (error) {
    process.stderr.write('[typescript error] ' + file + ': ' + error.message + '\n');
  }
  const sourceFile = ts.createSourceFile(file, text, ts.ScriptTarget.Latest, true);
  const parsed = {
    path: file,
    text: text,
    sourceFile: sourceFile,
    lines: text.split(/\r\n|\r|\n/),
    lineStarts: lineStarts(text),
    commentByLine: new Map(),
    packageFqn: ROOT_PACKAGE,
    expectedTypes: new Set(),
    importedNames: new Set(),
    importedTypeNames: new Map(),
    importedModules: new Set(),
    moduleBindings: new Map(),
  };
  parsed.commentByLine = commentIndex(parsed);
  return parsed;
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
    if (ts.isImportDeclaration(statement)) {
      collectEsImport(file, statement);
      continue;
    }
    // `export { A } from './other'` and `export * from './other'` are an
    // import of the module that is named: the file reaches it, and the
    // names it hands out are the names of that module.
    if (ts.isExportDeclaration(statement) && statement.moduleSpecifier
        && ts.isStringLiteral(statement.moduleSpecifier)) {
      collectEsImport(file, statement);
      continue;
    }
    // `import x = require('./other')` is an import of the TypeScript
    // family, and it binds a name the way an import declaration does.
    if (ts.isImportEqualsDeclaration(statement) && ts.isExternalModuleReference(statement.moduleReference)) {
      const specifier = statement.moduleReference.expression;
      if (!ts.isStringLiteral(specifier)) {
        continue;
      }
      const name = statement.name.text;
      file.importedNames.add(name);
      recordImport(file, specifier.text);
      collectExpectedTypes(file, specifier.text, [[name, name]]);
      continue;
    }
    // `const { A } = require('./other')` is an import of the CommonJS
    // way: the names it binds are the names of the module it names.
    if (ts.isVariableStatement(statement)) {
      for (const declaration of statement.declarationList.declarations) {
        const required = requireCall(declaration.initializer);
        if (!required) {
          continue;
        }
        recordImport(file, required);
        const pairs = requiredPairs(declaration.name);
        for (const pair of pairs) {
          file.importedNames.add(pair[1]);
          file.importedTypeNames.set(pair[1], pair[0]);
        }
        collectExpectedTypes(file, required, pairs);
        // `const other = require('./other')` binds the module itself, and
        // the module may hand out a function that has no name of its own:
        // the binding is kept, so that the call of the name can reach the
        // function that the module holds.
        if (ts.isIdentifier(declaration.name)) {
          const target = resolveModule(file, required);
          if (target) {
            file.moduleBindings.set(declaration.name.text, normalizePath(target.path));
          }
        }
      }
    }
  }
}

/**
 * The import of an ES module, with the names it binds.
 *
 * <p>The names the imports of the file bind are the names a global
 * variable may be known by: a variable that is imported under another
 * name is read under that name.
 *
 * <p>A re-export is an import as well: `export { A } from './other'`
 * binds the name A of the module './other', and `export * from
 * './other'` binds every name of it. The names of a star re-export
 * cannot be enumerated here, so only the module itself is reached.
 */
function collectEsImport(file, statement) {
  for (const name of boundNames(statement)) {
    file.importedNames.add(name);
  }
  const specifier = statement.moduleSpecifier;
  if (!ts.isStringLiteral(specifier)) {
    return;
  }
  recordImport(file, specifier.text);
  const pairs = importPairs(statement);
  for (const pair of pairs) {
    // The name the file binds is the name it reads the type under, and the
    // name of the type is the name the module writes.
    file.importedTypeNames.set(pair[1], pair[0]);
  }
  collectExpectedTypes(file, specifier.text, pairs);
}

/**
 * The names that an import or a re-export binds, with the names they
 * carry in the module they come from.
 *
 * <p>An import binds a name of its own and reads it under the name of
 * the module: `import { A as B }` binds B and reads A. A re-export hands
 * the names of the module out under the names it writes: `export { A as
 * B } from './other'` hands A out as B.
 */
function importPairs(statement) {
  const pairs = [];
  if (ts.isImportDeclaration(statement)) {
    const clause = statement.importClause;
    if (clause && clause.namedBindings && ts.isNamedImports(clause.namedBindings)) {
      for (const element of clause.namedBindings.elements) {
        const local = element.name.text;
        const source = element.propertyName ? element.propertyName.text : local;
        pairs.push([source, local]);
      }
    }
    return pairs;
  }
  const clause = statement.exportClause;
  if (clause && clause.elements) {
    for (const specifier of clause.elements) {
      const source = specifier.propertyName || specifier.name;
      const local = specifier.name;
      if (source && ts.isIdentifier(source) && local && ts.isIdentifier(local)) {
        pairs.push([source.text, local.text]);
      }
    }
  }
  return pairs;
}

/**
 * The names that a module of the project is expected to hold.
 *
 * <p>A name that is imported from a relative path belongs to the project:
 * when the project does not hold it, the model misses a type that is
 * really there. A name that comes from a package belongs to a library,
 * and its absence from the model is not a gap in it.
 */
function collectExpectedTypes(file, moduleName, pairs) {
  if (!moduleName.startsWith('./') && !moduleName.startsWith('../')) {
    return;
  }
  for (const pair of pairs) {
    if (declaresType(file, moduleName, pair[0])) {
      file.expectedTypes.add(pair[1]);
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

/**
 * The module a call of `require` names, when the call is one.
 *
 * <p>The call is the import of the CommonJS way: `require('./other')`
 * names the file the module comes from, the way an import declaration
 * does.
 */
function requireCall(node) {
  if (!node || !ts.isCallExpression(node)) {
    return null;
  }
  if (!ts.isIdentifier(node.expression) || node.expression.text !== 'require') {
    return null;
  }
  if (node.arguments.length !== 1) {
    return null;
  }
  const argument = node.arguments[0];
  return ts.isStringLiteral(argument) ? argument.text : null;
}

/**
 * The names that a binding of a CommonJS import binds, with the names
 * they carry in the module they come from.
 *
 * <p>`const { A, B } = require('./other')` binds the names of the object
 * the module hands out, and `const other = require('./other')` binds the
 * module itself. A name that is bound under another name reads the name
 * of the module: `const { A: B } = require('./other')` binds B and reads
 * A.
 */
function requiredPairs(name) {
  if (ts.isIdentifier(name)) {
    return [[name.text, name.text]];
  }
  if (ts.isObjectBindingPattern(name)) {
    const pairs = [];
    for (const element of name.elements) {
      if (!ts.isIdentifier(element.name)) {
        continue;
      }
      const local = element.name.text;
      const source = element.propertyName && ts.isIdentifier(element.propertyName)
        ? element.propertyName.text
        : local;
      pairs.push([source, local]);
    }
    return pairs;
  }
  return [];
}

/** Whether the file a relative import points at declares a type of that name. */
function declaresType(file, moduleName, name) {
  const target = resolveModule(file, moduleName);
  if (!target) {
    return false;
  }
  for (const statement of target.sourceFile.statements) {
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
 * The file an import points at, when it is one of the project files.
 *
 * <p>A relative name is resolved against the directory of the file that
 * imports it. A name that is not relative is resolved the way the compiler
 * resolves it: through the "paths" of the configuration of the project and
 * through its base directory.
 */
function resolveModule(file, moduleName) {
  const directory = path.dirname(file.path);
  const base = path.resolve(directory, moduleName);
  const suffixes = file.suffixes || ['.ts', '.tsx'];
  const candidates = moduleCandidates(base, suffixes);
  for (const candidate of aliasedCandidates(file, moduleName)) {
    candidates.push(candidate);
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
 * The files a name of a module stands for.
 *
 * <p>The name stands for the file that carries the extension of the
 * dialect, and for the file of the directory of that name. A name that
 * already carries an extension stands for the file itself: the import of
 * a CommonJS module often writes it.
 */
function moduleCandidates(base, suffixes) {
  const candidates = [];
  for (const suffix of suffixes) {
    if (base.endsWith(suffix)) {
      candidates.push(base);
      continue;
    }
    candidates.push(base + suffix);
    candidates.push(path.join(base, 'index' + suffix));
  }
  return candidates;
}

/**
 * The files that a name of the configuration of the project points at.
 *
 * <p>A project may map a name onto a directory of its own - the "@app/*"
 * alias of the "paths" - and the compiler resolves such a name with those
 * mappings. The script resolves them the same way, so that an import that
 * names an alias is the import of a file of the project.
 *
 * <p>The patterns are tried from the longest to the shortest one, which is
 * the order the compiler uses: the more specific mapping wins.
 */
function aliasedCandidates(file, moduleName) {
  const project = file.projectConfig;
  if (!project) {
    return [];
  }
  const declared = project.options;
  // A mapping without a base directory is relative to the configuration
  // itself, which is what the compiler does.
  const base = declared.baseUrl || path.dirname(project.file);
  const paths = declared.paths;
  const candidates = [];
  if (paths) {
    const patterns = Object.keys(paths).sort(function (first, second) {
      return second.length - first.length;
    });
    for (const pattern of patterns) {
      const star = pattern.indexOf('*');
      if (star < 0) {
        if (pattern !== moduleName) {
          continue;
        }
        for (const target of paths[pattern]) {
          candidates.push(path.resolve(base, target));
        }
        continue;
      }
      const prefix = pattern.slice(0, star);
      const suffix = pattern.slice(star + 1);
      if (moduleName.length < prefix.length + suffix.length) {
        continue;
      }
      if (!moduleName.startsWith(prefix) || !moduleName.endsWith(suffix)) {
        continue;
      }
      const matched = moduleName.slice(prefix.length, moduleName.length - suffix.length);
      for (const target of paths[pattern]) {
        candidates.push(path.resolve(base, target.replace('*', matched)));
      }
    }
  }
  if (!isRelativeName(moduleName)) {
    candidates.push(path.resolve(base, moduleName));
  }
  const expanded = [];
  const suffixes = file.suffixes || ['.ts', '.tsx'];
  for (const candidate of candidates) {
    for (const suffix of suffixes) {
      expanded.push(candidate + suffix);
      expanded.push(path.join(candidate, 'index' + suffix));
    }
  }
  return expanded;
}

/** Whether the name of a module is a relative one. */
function isRelativeName(moduleName) {
  return moduleName.startsWith('.') || path.isAbsolute(moduleName);
}

/**
 * The path of a file, with the slashes of every platform.
 *
 * The compiler writes the paths of the files it read with the slashes of
 * the platform and in the case of the file system, so the paths are brought
 * to one shape before they are compared: the model and the compiler have to
 * talk about the same file.
 */
function normalizePath(filePath) {
  const resolved = path.resolve(filePath).replace(/\\/g, '/');
  return process.platform === 'win32' ? resolved.toLowerCase() : resolved;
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
 * The names that the file hands out with an export statement.
 *
 * A type that carries the export modifier is exported. A type that is
 * exported at the bottom of the file with `export { Name }` carries no
 * modifier at all, and the statement is the only place where the
 * exposure shows.
 *
 * <p>The CommonJS way of handing a name out is the assignment to
 * `module.exports` or to `exports`: `module.exports = Name` hands out
 * the name Name, `module.exports = { A, B }` hands out the names A and
 * B, and `exports.Name = ...` hands out the name Name. A name that is
 * written as a property of the object that is handed out is the name
 * of the property, for the object is what the module gives away.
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
    } else if (ts.isExpressionStatement(statement)) {
      for (const name of commonJsExported(statement.expression)) {
        names.add(name);
      }
    }
  }
  return names;
}

/**
 * The names that an expression hands out in the CommonJS way.
 *
 * <p>The expression is the right hand side of an assignment to
 * `module.exports` or to `exports`, or an assignment to a property of
 * `module.exports`. An object literal hands out the names of its
 * properties, and a name hands out itself.
 */
function commonJsExported(expression) {
  const names = [];
  if (!ts.isBinaryExpression(expression) || expression.operatorToken.kind !== ts.SyntaxKind.EqualsToken) {
    return names;
  }
  const left = expression.left;
  const right = expression.right;
  if (isModuleExports(left)) {
    if (ts.isIdentifier(right)) {
      names.push(right.text);
    } else if (ts.isObjectLiteralExpression(right)) {
      for (const property of right.properties) {
        if (ts.isShorthandPropertyAssignment(property)) {
          names.push(property.name.text);
        } else if (ts.isPropertyAssignment(property) && ts.isIdentifier(property.name)) {
          names.push(property.name.text);
        }
      }
    }
    return names;
  }
  // `exports.Name = ...` and `module.exports.Name = ...`.
  if (ts.isPropertyAccessExpression(left) && ts.isIdentifier(left.name)) {
    const owner = left.expression;
    if ((ts.isIdentifier(owner) && owner.text === 'exports') || isModuleExports(owner)) {
      names.push(left.name.text);
    }
  }
  return names;
}

/** Whether the expression is `module.exports`. */
function isModuleExports(expression) {
  return ts.isPropertyAccessExpression(expression)
    && ts.isIdentifier(expression.expression)
    && expression.expression.text === 'module'
    && expression.name.text === 'exports';
}

/**
 * The function that a file hands out the CommonJS way.
 *
 * <p>`module.exports = async (npm, opts) => { ... }` hands out a function
 * that has no name of its own. The module holds it all the same, so the
 * model holds it as a member of the package the module belongs to, under
 * the name of the module itself: the name the source calls it by is the
 * name that the importer binds it under, and that name belongs to the
 * importer.
 */
function collectModuleFunction(ctx, file) {
  for (const statement of file.sourceFile.statements) {
    if (!ts.isExpressionStatement(statement)) {
      continue;
    }
    const expression = statement.expression;
    if (!ts.isBinaryExpression(expression)
        || expression.operatorToken.kind !== ts.SyntaxKind.EqualsToken
        || !isModuleExports(expression.left)) {
      continue;
    }
    const right = expression.right;
    if (!ts.isArrowFunction(right) && !ts.isFunctionExpression(right)) {
      continue;
    }
    const member = addPackageMember(ctx, file, right, file.packageFqn, moduleFunctionName(file), null);
    if (member) {
      ctx.moduleFunctions.set(normalizePath(file.path), member.fqn);
    }
  }
}

/** The name that the function of a module is known by: the name of the module. */
function moduleFunctionName(file) {
  const base = path.basename(file.path);
  const dot = base.indexOf('.');
  return dot > 0 ? base.substring(0, dot) : base;
}
/** Registers the types, their attributes and their members. */
function collectTypes(ctx) {
  for (const file of ctx.files) {
    file.exportedNames = exportedNames(file.sourceFile.statements);
    collectStatements(ctx, file, file.sourceFile.statements, file.packageFqn, '');
    collectModuleFunction(ctx, file);
  }
}

function collectStatements(ctx, file, statements, packageFqn, namespacePrefix) {
  for (const statement of statements) {
    if (ts.isClassDeclaration(statement)) {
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
          // name but two. The names that a require binds are imports and not
          // variables, so the import machinery reads them.
          if (!requireCall(declaration.initializer)) {
            for (const binding of boundElements(declaration.name)) {
              addPackageAttribute(ctx, file, declaration, packageFqn, binding);
            }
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
    process.stderr.write('[typescript warning] ' + file.path + ': the type ' + fqn
      + ' is declared twice and was kept once\n');
    return;
  }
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
    unusedImports: [],
    namespacePrefix: namespacePrefix,
    node: node,
    file: file,
  };
  ctx.types.set(fqn, type);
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
      addAttribute(ctx, file, type, member, member.name.text, false);
    }
    return;
  }

  for (const member of node.members) {
    collectMember(ctx, file, type, member);
  }
  if (ctx.dialect.asksTheCompiler) {
    collectAssignedState(ctx, file, type);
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
    process.stderr.write('[typescript warning] ' + file.path + ': the type ' + fqn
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
    unusedImports: [],
    namespacePrefix: namespacePrefix,
    node: node,
    file: file,
  };
  ctx.types.set(fqn, type);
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
    file: file,
    node: candidate.node,
  };
  ctx.attributes.set(fqn, attribute);
  type.attributes.push(attribute);
}

function collectMember(ctx, file, type, member) {
  // The access level is written on the declaration of the member, even when
  // the member is the function that a property holds. The member stands in
  // a class, so the scope it lives in is the class.
  const visibility = visibilityOf(ctx.dialect, member, true);
  if (ts.isPropertyDeclaration(member)) {
    if (member.initializer
        && (ts.isArrowFunction(member.initializer) || ts.isFunctionExpression(member.initializer))) {
      // A class property that holds a function is a method of the class.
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

/** Whether a parameter of a constructor declares a property of the class. */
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

/**
 * The name of a property, whatever shape it was written in.
 *
 * A private field is written with a hash in front of its name, and the
 * compiler keeps the hash in the name of the node. The name is taken as it
 * is written, so that a private field and a public field of the same name
 * are two attributes of the type and not one.
 */
function propertyName(name) {
  if (!name) {
    return null;
  }
  if (ts.isIdentifier(name) || ts.isStringLiteral(name) || ts.isNumericLiteral(name)
      || ts.isPrivateIdentifier(name)) {
    return name.text;
  }
  return null;
}

/**
 * Whether the operator of an expression writes the state of the class.
 *
 * <p>An assignment writes it, and so does an assignment that changes it in
 * place. A comparison and a logical operation only read it: `this.ready &&
 * other` says that the class has a state called `ready`, but it does not put
 * a value into it, and a state that no value is ever put into is not a state
 * of the class.
 */
function isAssignment(kind) {
  return kind === ts.SyntaxKind.EqualsToken
      || kind === ts.SyntaxKind.PlusEqualsToken
      || kind === ts.SyntaxKind.MinusEqualsToken
      || kind === ts.SyntaxKind.AsteriskEqualsToken
      || kind === ts.SyntaxKind.SlashEqualsToken
      || kind === ts.SyntaxKind.PercentEqualsToken
      || kind === ts.SyntaxKind.LessThanLessThanEqualsToken
      || kind === ts.SyntaxKind.GreaterThanGreaterThanEqualsToken
      || kind === ts.SyntaxKind.AmpersandEqualsToken
      || kind === ts.SyntaxKind.BarEqualsToken
      || kind === ts.SyntaxKind.CaretEqualsToken
      || kind === ts.SyntaxKind.AsteriskAsteriskEqualsToken
      || kind === ts.SyntaxKind.QuestionQuestionEqualsToken;
}
/**
 * The state that the members of a class assign to it.
 *
 * <p>A JavaScript class may declare its state as a field of the class or as
 * an assignment to `this` in one of its members, and the second way is the
 * ordinary one in a lot of code. A class that only assigns its state in the
 * constructor holds no field at all, and the model would say that it holds
 * no state and that it reads no data of its own.
 *
 * <p>The state is recorded as an attribute of the class, and the compiler is
 * asked about the values that are put into it: the type of the state is the
 * type of the value that is assigned to it.
 *
 * <p>An assignment that changes the state in place - `this.count += 1` - says
 * that the state is there, but it says nothing about the value that is put
 * into it, so it gives the state and not its type.
 */
function collectAssignedState(ctx, file, type) {
  const assignments = new Map();
  for (const member of type.members) {
    const body = member.node && member.node.body;
    if (!body) {
      continue;
    }
    const visit = function (node) {
      if (ts.isBinaryExpression(node)
          && isAssignment(node.operatorToken.kind)
          && ts.isPropertyAccessExpression(node.left)
          && node.left.expression.kind === ts.SyntaxKind.ThisKeyword) {
        const name = node.left.name.text;
        if (name) {
          const list = assignments.get(name) || [];
          list.push(node);
          assignments.set(name, list);
        }
      }
      ts.forEachChild(node, visit);
    };
    ts.forEachChild(body, visit);
  }
  for (const entry of assignments) {
    const name = entry[0];
    const nodes = entry[1];
    if (ctx.attributes.has(type.fqn + '.' + name)) {
      // The class declares the state itself, and the declaration is what
      // the model holds.
      continue;
    }
    const values = [];
    for (const node of nodes) {
      if (node.operatorToken.kind === ts.SyntaxKind.EqualsToken) {
        values.push(node.right);
      }
    }
    addAttribute(ctx, file, type, nodes[0].left, name, false, values);
  }
}

function addAttribute(ctx, file, type, node, name, isStatic, valueNodes) {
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
    // The values that are put into the state of the class, for a state that
    // the class does not declare: they are what the compiler is asked about.
    valueNodes: valueNodes || null,
    typeFqn: null,
    accessors: [],
    // The attribute belongs to a type, so it lives in the class of the
    // type that declares it.
    visibility: visibilityOf(ctx.dialect, node, true),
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
  const existing = ctx.members.get(fqn);
  if (existing) {
    if (!node.body) {
      // A declaration without a body is a signature: it says that the
      // member exists, and the member that was found already says what
      // it does. The signatures of an overload set are one member.
      return;
    }
    if (existing.node.body) {
      // Two bodies for one name and one arity: the member is really
      // declared twice, and only one of them can be kept.
      process.stderr.write('[typescript warning] ' + file.path + ': the member ' + fqn
        + ' is declared twice and was kept once\n');
      return;
    }
    // The member was found as a signature first, and its body is here
    // now: the body is the member, and the signature is folded into it.
    foldMember(file, existing, node, options.visibility);
    return;
  }
  const startLine = lineOf(file, node.getStart(file.sourceFile));
  const endLine = lineOf(file, node.getEnd());
  const visibility = options.visibility || VISIBILITY_PACKAGE;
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
    calledMethods: [],
    calledTypes: [],
    referencedTypes: [],
    callChains: [],
    sourceLineHashes: [],
    globalAccesses: [],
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

/**
 * Folds a declaration into the member that was found already.
 *
 * A member may be declared more than once: an overload set declares the
 * signature of a method first and its body afterwards, and the two are one
 * member. The body is the member, because the signature carries no code,
 * and the lines and the measures of the member are the ones of the body.
 */
function foldMember(file, member, node, visibility) {
  member.node = node;
  member.parameters = node.parameters || [];
  member.startLine = lineOf(file, node.getStart(file.sourceFile));
  member.endLine = lineOf(file, node.getEnd());
  member.loc = Math.max(member.endLine - member.startLine + 1, 0);
  member.nloc = codeLines(file, member.startLine, member.endLine).length;
  member.complexity = 1;
  member.maxNesting = 0;
  const measured = measure(node.body, 0, { complexity: 1, maxDepth: 0 });
  member.complexity = measured.complexity;
  member.maxNesting = measured.maxDepth;
  member.sourceLineHashes = sourceLineHashes(file, member.startLine, member.endLine);
  if (visibility) {
    member.visibility = visibility;
    member.isPublic = member.visibility === VISIBILITY_PUBLIC;
  }
}

/** A function of a file that belongs to no class. */
function addPackageMember(ctx, file, node, packageFqn, name, declaration) {
  const pkg = ctx.packages.get(packageFqn);
  if (!pkg) {
    return;
  }
  const parameters = node.parameters || [];
  const arity = parameters.length;
  const fqn = packageFqn + '.' + name + '(' + arity + ')';
  const existing = ctx.members.get(fqn);
  if (existing) {
    if (!node.body) {
      // A declaration without a body is a signature: it says that the
      // function exists, and the function that was found already says
      // what it does. The signatures of an overload set are one member.
      return;
    }
    if (existing.node.body) {
      // Two bodies for one name and one arity: the function is really
      // declared twice, and only one of them can be kept.
      process.stderr.write('[typescript warning] ' + file.path + ': the function ' + fqn
        + ' is declared twice and was kept once\n');
      return;
    }
    // The function was found as a signature first, and its body is here
    // now: the body is the function, and the signature is folded into it.
    foldMember(file, existing, node, visibilityOf(ctx.dialect, node, false));
    return;
  }
  const startLine = lineOf(file, node.getStart(file.sourceFile));
  const endLine = lineOf(file, node.getEnd());
  // The function stands at the file scope, so it is bound to that file.
  const visibility = visibilityOf(ctx.dialect, node, false);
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
    calledMethods: [],
    calledTypes: [],
    referencedTypes: [],
    callChains: [],
    sourceLineHashes: [],
    globalAccesses: [],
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
  return member;
}

/**
 * A variable of a file that belongs to no class.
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
    // The variable stands at the file scope, so it is bound to that file.
    visibility: visibilityOf(ctx.dialect, declaration, false),
    file: file,
    // The node of a name that a destructuring binds is the binding and not
    // the declaration: the compiler asks about the binding and knows the
    // type of the name.
    node: binding ? binding : declaration,
  };
  ctx.attributes.set(fqn, attribute);
  pkg.attributes.push(attribute);
  // A variable that stands at the file scope is a global variable: it
  // belongs to no type. The declaration is kept, because it is what tells
  // a global variable apart from the local one that hides it. The name of a
  // destructuring is bound by the pattern, and the compiler names the
  // binding element and not the declaration.
  ctx.globals.set(binding ? binding : declaration, attribute);
  if (binding) {
    ctx.globals.set(binding.name, attribute);
  }
  ctx.globalNames.add(name);
}

// ---------------------------------------------------------------------------
// The unused imports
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
 * A namespace import binds names the extractor cannot enumerate, and a side
 * effect import binds no name at all, so neither of them is reported.
 *
 * The imports belong to the type that declares the file: the one whose name
 * is the name of the file, or the first one the file declares. A file that
 * declares no type has nowhere to keep the fact, so it reports nothing.
 */
function recordUnusedImports(ctx) {
  for (const file of ctx.files) {
    const owner = ownerOfFile(ctx, file);
    if (!owner) {
      continue;
    }
    const body = bodyWithoutImports(file);
    for (const statement of file.sourceFile.statements) {
      for (const name of boundNamesOf(statement)) {
        if (!mentions(body, name)) {
          owner.unusedImports.push(name);
        }
      }
    }
  }
}

/**
 * The names that an import statement binds in the file that writes it.
 *
 * <p>An import declaration binds the names it imports, an import equals
 * binds the name it is written under, and a call of `require` binds the
 * names of the object that the module hands out.
 */
function boundNamesOf(statement) {
  if (ts.isImportDeclaration(statement)) {
    return boundNames(statement);
  }
  if (ts.isImportEqualsDeclaration(statement)
      && ts.isExternalModuleReference(statement.moduleReference)) {
    return [statement.name.text];
  }
  if (ts.isVariableStatement(statement)) {
    const names = [];
    for (const declaration of statement.declarationList.declarations) {
      if (!requireCall(declaration.initializer)) {
        continue;
      }
      for (const pair of requiredPairs(declaration.name)) {
        names.push(pair[1]);
      }
    }
    return names;
  }
  return [];
}

/** The type that owns the imports of the file. */
function ownerOfFile(ctx, file) {
  const declared = [];
  for (const type of ctx.types.values()) {
    if (type.file === file && type.namespacePrefix === '') {
      declared.push(type);
    }
  }
  if (declared.length === 0) {
    return null;
  }
  const fileName = fileNameOf(file);
  for (const type of declared) {
    if (type.simpleName === fileName) {
      return type;
    }
  }
  return declared[0];
}

/** The name of the file the types were read from, without its extension. */
function fileNameOf(file) {
  const name = path.basename(file.path);
  const dot = name.lastIndexOf('.');
  return dot < 0 ? name : name.substring(0, dot);
}

/**
 * The text of the file without its import statements.
 *
 * The statements are cut out of the text by the range the compiler gives
 * them, so that an import that is written on several lines is cut out as a
 * whole.
 */
function bodyWithoutImports(file) {
  const ranges = [];
  for (const statement of file.sourceFile.statements) {
    if (ts.isImportDeclaration(statement)) {
      ranges.push([statement.getStart(file.sourceFile), statement.getEnd()]);
      continue;
    }
    // `import x = require('./other')` is an import as well, and the name
    // it binds is not a use of it.
    if (ts.isImportEqualsDeclaration(statement)
        && ts.isExternalModuleReference(statement.moduleReference)) {
      ranges.push([statement.getStart(file.sourceFile), statement.getEnd()]);
      continue;
    }
    // The names a call of `require` binds are written in the call itself,
    // so the declaration is cut out as well: a name that is written
    // nowhere else is a name that nothing uses.
    if (ts.isVariableStatement(statement)) {
      for (const declaration of statement.declarationList.declarations) {
        if (!requireCall(declaration.initializer)) {
          continue;
        }
        ranges.push([declaration.getStart(file.sourceFile), declaration.getEnd()]);
      }
    }
  }
  if (ranges.length === 0) {
    return file.text;
  }
  ranges.sort(function (a, b) { return a[0] - b[0]; });
  const parts = [];
  let at = 0;
  for (const range of ranges) {
    if (range[0] > at) {
      parts.push(file.text.substring(at, range[0]));
    }
    at = range[1];
  }
  if (at < file.text.length) {
    parts.push(file.text.substring(at));
  }
  return parts.join('');
}

/**
 * The names an import declaration binds.
 *
 * The name of a default import is the name it binds, and a named import binds
 * the name it is known by in the file - "import { a as b }" binds "b".
 * A namespace import binds names that cannot be enumerated here, and a side
 * effect import binds no name at all.
 */
function boundNames(statement) {
  const names = [];
  const clause = statement.importClause;
  if (!clause) {
    return names;
  }
  if (clause.name) {
    names.push(clause.name.text);
  }
  const bindings = clause.namedBindings;
  if (bindings && ts.isNamedImports(bindings)) {
    for (const element of bindings.elements) {
      names.push(element.name.text);
    }
  }
  return names;
}

/** Whether the text mentions the name as a whole word. */
function mentions(body, name) {
  if (!name) {
    return false;
  }
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return new RegExp('\\b' + escaped + '\\b').test(body);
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
    process.stderr.write('[typescript warning] the libraries of the language are missing ('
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
  collectCallSiteTypes(ctx);
  for (const member of ctx.members.values()) {
    for (let index = 0; index < member.parameters.length; index++) {
      const parameter = member.parameters[index];
      const resolved = parameterTypeNames(ctx, checker, member, parameter, index);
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
    const returned = returnTypeNames(ctx, checker, member);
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
 * A TypeScript source states the type of an attribute in an annotation, and
 * the annotation is read the way it always was. A JavaScript source states
 * it in the annotations of the compiler and in the values themselves, and
 * there is no annotation of TypeScript to read: the compiler is asked about
 * the declaration itself.
 */
function attributeType(ctx, checker, attribute) {
  if (attribute.valueNodes && attribute.valueNodes.length > 0) {
    return assignedType(ctx, checker, attribute);
  }
  if (ctx.dialect.asksTheCompiler || (attribute.node && ts.isBindingElement(attribute.node))) {
    // The compiler knows the type of every name that a destructuring binds,
    // and it is the only one that knows it: the annotation of the
    // declaration is the type of the object that is taken apart.
    const declared = declaredType(ctx, checker, typeAt(checker, attribute.node));
    referenceType(ctx, REFERENCE_TYPE, attribute.file, declared.name, declared.fqn,
        lineOfNode(attribute.file, attribute.typeNode || attribute.node));
    return declared.fqn;
  }
  const resolved = resolvedTypeNames(ctx, checker, attribute.file, attribute.typeNode);
  return resolved.length > 0 ? resolved[0] : null;
}

/**
 * The type of a state that the class does not declare.
 *
 * <p>The compiler knows the type of every value that is put into the state,
 * so the type of the state is the type of the value - as long as every
 * assignment agrees on it. Two assignments that do not agree leave the state
 * without a type: nothing says which of the two it holds.
 */
function assignedType(ctx, checker, attribute) {
  const found = new Set();
  for (const expression of attribute.valueNodes) {
    const declared = declaredType(ctx, checker, typeAt(checker, expression));
    if (declared.fqn) {
      found.add(declared.fqn);
    }
  }
  if (found.size !== 1) {
    return null;
  }
  const fqn = found.values().next().value;
  referenceType(ctx, REFERENCE_TYPE, attribute.file, simpleNameOf(fqn), fqn,
      lineOfNode(attribute.file, attribute.typeNode || attribute.node));
  return fqn;
}


/**
 * The types that a parameter names.
 *
 * A JavaScript source states no annotation, so the compiler is asked about
 * the declaration itself, and it answers with one type.
 */
function parameterTypeNames(ctx, checker, member, parameter, index) {
  if (ctx.dialect.asksTheCompiler) {
    const declared = declaredType(ctx, checker, typeAt(checker, parameter));
    if (declared.fqn) {
      referenceType(ctx, REFERENCE_TYPE, member.file, declared.name, declared.fqn,
          lineOfNode(member.file, parameter.type || parameter));
      return [declared.fqn];
    }
    // A JavaScript source writes no annotation, so the compiler answers
    // with "any" for a parameter that nobody described. The call sites
    // that fill the parameter know what they fill it with.
    const inferred = inferredParameterType(ctx, member, index);
    if (inferred) {
      referenceType(ctx, REFERENCE_TYPE, member.file, inferred, inferred,
          lineOfNode(member.file, parameter.type || parameter));
      return [inferred];
    }
    if (callSitesDisagree(ctx, member, index)) {
      // The call sites fill the parameter with more than one type, so it
      // holds one of them or the other: the shape of the body does not say
      // which one it is.
      referenceType(ctx, REFERENCE_TYPE, member.file, declared.name, declared.fqn,
          lineOfNode(member.file, parameter.type || parameter));
      return [];
    }
    // A method that nobody calls has no call site that fills its
    // parameters, and the members that are called on a parameter say what
    // it holds.
    const used = usedTypeOfParameter(ctx, member, parameter);
    if (used) {
      referenceType(ctx, REFERENCE_TYPE, member.file, used, used,
          lineOfNode(member.file, parameter.type || parameter));
      return [used];
    }
    referenceType(ctx, REFERENCE_TYPE, member.file, declared.name, declared.fqn,
        lineOfNode(member.file, parameter.type || parameter));
    return [];
  }
  const resolved = resolvedTypeNames(ctx, checker, member.file, parameter.type);
  if (resolved.length > 0) {
    return resolved;
  }
  if (callSitesDisagree(ctx, member, index)) {
    return resolved;
  }
  // A parameter that carries no annotation says nothing, and the members
  // that are called on it say what it holds.
  const used = usedTypeOfParameter(ctx, member, parameter);
  if (used) {
    referenceType(ctx, REFERENCE_TYPE, member.file, used, used,
        lineOfNode(member.file, parameter.type || parameter));
    return [used];
  }
  return resolved;
}

/**
 * Whether the call sites fill a parameter with more than one type.
 *
 * <p>A parameter that the call sites fill with two types holds one of them
 * or the other, and nothing in the body of the member says which one it is.
 * The shape of the body may not settle what the call sites leave open.
 *
 * @param ctx    the context of the project
 * @param member the member that holds the parameter
 * @param index  the number of the parameter
 * @return whether the call sites disagree
 */
function callSitesDisagree(ctx, member, index) {
  if (index === undefined || index === null || index < 0) {
    return false;
  }
  const found = ctx.callSiteTypes.get(member.fqn + '#' + index);
  return found !== undefined && found.size > 1;
}

/**
 * The type of a parameter, as the members that are called on it say it.
 *
 * <p>A JavaScript parameter carries no annotation, and a method that nobody
 * calls has no call site that says what its parameters hold. The body of the
 * method says something else: the members that are called on a parameter are
 * members of its type.
 *
 * <p>Only the types that the file can name are candidates, and only one
 * candidate may survive: a parameter whose members are held by two types of
 * the file keeps no type, because nothing says which of the two it is.
 *
 * @param ctx       the context of the project
 * @param member    the member that holds the parameter
 * @param parameter the parameter
 * @return the qualified name of the type, or null when there is none
 */
function usedTypeOfParameter(ctx, member, parameter) {
  if (!parameter || !parameter.name || !parameter.name.text) {
    return null;
  }
  const calls = callsMadeOnName(member, parameter.name.text);
  if (calls.length === 0) {
    return null;
  }
  let narrowed = scopedTypeFqns(ctx, member.file);
  if (narrowed.length === 0) {
    return null;
  }
  for (const call of calls) {
    const matching = narrowed.filter(function (fqn) {
      return findMemberInHierarchy(ctx, fqn, call.name, call.arity) !== null;
    });
    if (matching.length === 0) {
      // No type of the file holds the member, so the parameter is not one
      // of them.
      return null;
    }
    narrowed = matching;
  }
  return narrowed.length === 1 ? narrowed[0] : null;
}

/**
 * The members that are called on a name in the body of a member.
 *
 * @param member the member whose body is read
 * @param name   the name the calls are made on
 * @return the calls, with the name of the member and the number of the
 *         arguments it is called with
 */
function callsMadeOnName(member, name) {
  const calls = [];
  if (!member.node || !member.node.body) {
    return calls;
  }
  const visit = function (node) {
    if (ts.isCallExpression(node) && ts.isPropertyAccessExpression(node.expression)) {
      const receiver = node.expression.expression;
      if (ts.isIdentifier(receiver) && receiver.text === name) {
        calls.push({
          name: node.expression.name.text,
          arity: node.arguments ? node.arguments.length : 0,
        });
      }
    }
    ts.forEachChild(node, visit);
  };
  ts.forEachChild(member.node.body, visit);
  return calls;
}

/**
 * The types that a file can name: the ones it declares and the ones it
 * imports.
 *
 * <p>A type that the file cannot name is not a candidate: the receiver of a
 * call is a value that came from somewhere, and the file says where from.
 *
 * @param ctx  the context of the project
 * @param file the file whose scope is read
 * @return the qualified names of the types
 */
function scopedTypeFqns(ctx, file) {
  const names = new Set();
  for (const source of file.importedTypeNames.values()) {
    names.add(source);
  }
  const found = [];
  for (const type of ctx.types.values()) {
    if (type.file && normalizePath(type.file.path) === normalizePath(file.path)) {
      found.push(type.fqn);
      continue;
    }
    if (names.has(type.simpleName)) {
      found.push(type.fqn);
    }
  }
  return found;
}

/**
 * The type of a parameter, as the call sites that fill it say it.
 *
 * A JavaScript parameter carries no annotation, so the compiler knows
 * nothing about it. The call sites know: the caller writes down what it
 * hands over. The type is taken when every call site that fills the
 * parameter agrees on it - a parameter that is filled with two different
 * types keeps no type, because nothing says which one it holds.
 */
function inferredParameterType(ctx, member, index) {
  if (index === undefined || index === null || index < 0) {
    return null;
  }
  const found = ctx.callSiteTypes.get(member.fqn + '#' + index);
  if (!found || found.size !== 1) {
    return null;
  }
  const names = Array.from(found);
  return names.length === 1 ? names[0] : null;
}

/**
 * The types the call sites of the project hand to the parameters.
 *
 * The pass walks the bodies of the members and looks at every call whose
 * receiver is a type of the project. The type of the argument is the type
 * of the value the caller hands over, and it is remembered for the
 * parameter it fills.
 */
function collectCallSiteTypes(ctx) {
  const checker = ctx.checker;
  for (const member of ctx.members.values()) {
    if (!member.node.body) {
      continue;
    }
    const visit = function (node) {
      if (ts.isCallExpression(node)) {
        recordCallSiteTypes(ctx, checker, member, node);
      }
      ts.forEachChild(node, visit);
    };
    ts.forEachChild(member.node.body, visit);
  }
}

/**
 * The types one call hands to the parameters of the member it calls.
 *
 * The call has to point at a member of the model, so that the type is
 * remembered for a parameter that exists. A call whose receiver is not
 * known says nothing about the parameters it fills.
 */
function recordCallSiteTypes(ctx, checker, member, call) {
  const callee = call.expression;
  let name = null;
  let owner = null;
  if (ts.isIdentifier(callee)) {
    name = callee.text;
  } else if (ts.isPropertyAccessExpression(callee)) {
    name = callee.name.text;
    owner = providerOfExpression(ctx, checker, member, callee.expression).fqn;
  } else {
    return;
  }
  if (!owner) {
    return;
  }
  const arity = call.arguments ? call.arguments.length : 0;
  const target = findCallTarget(ctx, member, owner, name, arity);
  if (!target) {
    return;
  }
  const args = call.arguments || [];
  for (let index = 0; index < args.length && index < target.arity; index++) {
    const fqn = argumentTypeFqn(ctx, checker, args[index]);
    if (!fqn) {
      continue;
    }
    const key = target.fqn + '#' + index;
    let found = ctx.callSiteTypes.get(key);
    if (!found) {
      found = new Set();
      ctx.callSiteTypes.set(key, found);
    }
    found.add(fqn);
  }
}

/** The qualified name of the type of a value the caller hands over. */
function argumentTypeFqn(ctx, checker, argument) {
  const type = typeAt(checker, argument);
  if (!type) {
    return null;
  }
  return fqnOfType(ctx, checker, type);
}

/**
 * The type of a name that stands for a parameter of the member, when the
 * call sites told what the parameter holds.
 *
 * The compiler does not know the type of a parameter that nobody
 * described, so the receiver of a call on it stays unknown. The type the
 * call sites gave is used instead, and the name is bound to it.
 */
function inferredTypeOfExpression(ctx, member, expression) {
  if (!member || !expression || !ts.isIdentifier(expression)) {
    return null;
  }
  const name = expression.text;
  for (let index = 0; index < member.parameters.length; index++) {
    const parameter = member.parameters[index];
    if (parameter.name && parameter.name.text === name) {
      const found = member.parameterTypes[index];
      if (!found || !ctx.types.has(found)) {
        return null;
      }
      return found;
    }
  }
  return null;
}

/** The types that a member gives back. */
function returnTypeNames(ctx, checker, member) {
  if (ctx.dialect.asksTheCompiler) {
    const declared = declaredType(ctx, checker, returnTypeOf(checker, member.node));
    referenceType(ctx, REFERENCE_TYPE, member.file, declared.name, declared.fqn,
        lineOfNode(member.file, member.node.type || member.node));
    return declared.fqn ? [declared.fqn] : [];
  }
  return resolvedTypeNames(ctx, checker, member.file, member.node.type);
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
 * The qualified name of a type, and the name it is known under.
 *
 * The type is the one the compiler inferred, and the name is the one it
 * would be reported under, so that a type of the project that is missing
 * can still be counted as a gap.
 */
function declaredType(ctx, checker, type) {
  if (!type) {
    return { fqn: null, name: '' };
  }
  let fqn = fqnOfType(ctx, checker, type);
  if (!fqn) {
    fqn = elementTypeOfChecker(ctx, checker, type);
  }
  return { fqn: fqn, name: typeNameOf(type) };
}

/** The type a member gives back, as the compiler sees it. */
function returnTypeOf(checker, node) {
  try {
    const signature = checker.getSignatureFromDeclaration(node);
    return signature ? signature.getReturnType() : null;
  } catch (error) {
    return null;
  }
}

/** The name a type is known under, when it has one. */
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
    if (ts.isJsxSelfClosingElement(node) || ts.isJsxElement(node)) {
      handleJsx(ctx, checker, member, node);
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
  if (!target && owner) {
    // The class may leave the member to the classes that derive from it:
    // the reference is counted and resolved, and no edge is drawn, for the
    // frontend cannot say which of them holds the member.
    if (findMemberInDerived(ctx, owner, name, arity)) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
      return;
    }
  }
  if (!target && !owner && ts.isIdentifier(callee)) {
    // The name may be the name that the module behind a `require` binds:
    // the module hands out a function that has no name of its own, and
    // the call of the name reaches the function that the module holds.
    const handed = findModuleFunction(ctx, member, name);
    if (handed) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
      member.calledMethods.push(handed.fqn);
      return;
    }
  }
  if (!target) {
    // The name was looked for in the model and was not found. It counts
    // only when the frontend can tell that the name belongs to the
    // project: the owner of the call is a type of the project, or the
    // project declares the name itself.
    if (owner && !ownerIsSequence) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, false, line, true);
    } else if (!owner && ts.isIdentifier(callee) && isProjectName(ctx, checker, callee)) {
      referenceType(ctx, REFERENCE_CALL, member.file, name, false, line, true);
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
 * A JSX element is a call to the component it names.
 *
 * <p>The markup of React is not a call expression, but it is a call: the
 * element <Card order={order} /> builds the component Card. Without this the
 * edges of the model of a project that is written in that markup are empty:
 * no call, no coupling and no chain, and the measures that are computed
 * over them say nothing.
 *
 * <p>The tag names either a type of the project - a component that is a
 * class, which is built by its constructor - or a member of the project - a
 * component that is a function. The first is a type the member depends on,
 * the second is a member the member calls.
 */
function handleJsx(ctx, checker, member, element) {
  const tag = element.tagName;
  if (!tag || !ts.isIdentifier(tag)) {
    return;
  }
  const name = tag.text;
  const line = lineOfNode(member.file, element);
  const typeFqn = fqnOfSymbol(ctx, checker, symbolOf(checker, tag));
  if (typeFqn) {
    // The tag names a type of the project: the element builds the
    // component, so the constructor of the component is called and the
    // component is a type the member depends on.
    referenceType(ctx, REFERENCE_TYPE, member.file, name, true, line, true);
    addReferenced(member, typeFqn);
    const target = constructorOf(ctx, typeFqn);
    if (target) {
      member.calledMethods.push(target.fqn);
      member.calledTypes.push(target.ownerFqn);
    }
    return;
  }
  // The tag names a member of the project: a component that is a function.
  const arity = element.attributes ? element.attributes.length : 0;
  const target = findCallTarget(ctx, member, null, name, arity);
  if (target) {
    referenceType(ctx, REFERENCE_CALL, member.file, name, true, line, true);
    member.calledMethods.push(target.fqn);
    if (target.ownerFqn && target.ownerFqn !== member.ownerFqn) {
      member.calledTypes.push(target.ownerFqn);
      addReferenced(member, target.ownerFqn);
    }
    return;
  }
  // The name was looked for in the model and was not found. It counts
  // only when the frontend can tell that the name belongs to the project.
  if (isProjectName(ctx, checker, tag)) {
    referenceType(ctx, REFERENCE_CALL, member.file, name, false, line, true);
  }
}

/** The constructor of a type, when the type declares one. */
function constructorOf(ctx, typeFqn) {
  const type = ctx.types.get(typeFqn);
  if (!type) {
    return null;
  }
  for (const candidate of type.members) {
    if (candidate.isConstructor) {
      return candidate;
    }
  }
  return null;
}

/**
 * The member of a type, or of one of the types it inherits from, that
 * carries a name.
 *
 * <p>The constructor is not one of them: the property that every object
 * has and that carries the name of the constructor is a property of the
 * language and not the constructor of the type.
 */
function findMemberNamed(ctx, typeFqn, name) {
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
    for (const candidate of type.members) {
      if (candidate.simpleName === name && !candidate.isConstructor) {
        return candidate;
      }
    }
    for (const supertype of type.supertypes) {
      stack.push(supertype);
    }
  }
  return null;
}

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
/**
 * The classes that derive from a type.
 *
 * <p>The index is built once, after the names of the types are resolved:
 * a class that derives from another one is the place where a member that
 * the base class leaves to its children is held.
 */
function indexDerivedTypes(ctx) {
  for (const type of ctx.types.values()) {
    for (const supertype of type.supertypes) {
      let derived = ctx.derivedTypes.get(supertype);
      if (!derived) {
        derived = new Set();
        ctx.derivedTypes.set(supertype, derived);
      }
      derived.add(type.fqn);
    }
  }
}

/**
 * The member that the classes derived from a type hold.
 *
 * <p>A class may leave a member to the classes that derive from it: the
 * base class reads `this.exec(args)`, and every concrete class declares
 * `exec`. The frontend cannot say which of them holds the member, so the
 * member is found and no edge is drawn - a wrong edge is worse than none.
 */
function findMemberInDerived(ctx, typeFqn, name, arity) {
  const seen = new Set();
  const stack = [typeFqn];
  while (stack.length > 0) {
    const current = stack.pop();
    if (!current || seen.has(current)) {
      continue;
    }
    seen.add(current);
    const derived = ctx.derivedTypes.get(current);
    if (!derived) {
      continue;
    }
    for (const child of derived) {
      const type = ctx.types.get(child);
      if (!type) {
        continue;
      }
      const candidates = type.members.filter(function (candidate) {
        return candidate.simpleName === name && !candidate.isConstructor;
      });
      const found = arity === null || arity === undefined
        ? (candidates.length > 0 ? candidates[0] : null)
        : pickByArity(candidates, arity);
      if (found) {
        return found;
      }
      stack.push(child);
    }
  }
  return null;
}

/**
 * The member a call points at.
 *
 * The name and the number of arguments have to match a member that the model
 * holds. When several members share a name, the one with the same number of
 * parameters is the one that is meant.
 */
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
 * The function that a module hands out, when the name is the name that the
 * importer binds it under.
 *
 * <p>A module that hands out a function that has no name of its own is
 * reached through the binding of the `require` that imports it: the name
 * the importer uses is the name of the function there, and the function
 * itself is the one that the module holds.
 */
function findModuleFunction(ctx, member, name) {
  const bindings = member.file.moduleBindings;
  if (!bindings) {
    return null;
  }
  const modulePath = bindings.get(name);
  if (!modulePath) {
    return null;
  }
  const fqn = ctx.moduleFunctions.get(modulePath);
  if (!fqn) {
    return null;
  }
  return ctx.members.get(fqn) || null;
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
    // The name may be a member of the type and not an attribute of it: a
    // property that holds a function is a member of the class, and reading
    // it reads a member and not a field that the model does not hold. The
    // reference is counted and resolved, and no edge is drawn: a member is
    // not data.
    if (findMemberNamed(ctx, provider.fqn, name)) {
      referenceType(ctx, REFERENCE_FIELD, member.file, name, true, line, true);
      return;
    }
    // The class may leave the member to the classes that derive from it:
    // the reference is counted and resolved, and no edge is drawn, for the
    // frontend cannot say which of them holds the member.
    if (findMemberInDerived(ctx, provider.fqn, name, null)) {
      referenceType(ctx, REFERENCE_FIELD, member.file, name, true, line, true);
      return;
    }
    // The property that every object of the language has belongs to the
    // language and not to the model of a project, so the read of it is not
    // a gap in the model.
    if (AMBIENT_ATTRIBUTES.has(name)) {
      referenceType(ctx, REFERENCE_FIELD, member.file, name, true, line, true);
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
  const element = elementTypeOfChecker(ctx, checker, type);
  if (element) {
    // An array is not a type of the project, but the elements of it may be.
    return { fqn: element, viaElement: true };
  }
  // The compiler knows nothing about a parameter that nobody described.
  // The call sites that fill the parameter know what it holds.
  const inferred = inferredTypeOfExpression(ctx, member, expression);
  if (inferred) {
    return { fqn: inferred, viaElement: false };
  }
  return { fqn: null, viaElement: true };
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
    // A name that a parameter or a variable carries is a name of the body
    // and not a declaration of the project. A name that a binding pattern
    // binds is such a name: it stands for a property of a value, and the
    // value may well be one that belongs to a library.
    if (ts.isParameter(declaration) || ts.isVariableDeclaration(declaration)
        || ts.isBindingElement(declaration)) {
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
// The globals
// ---------------------------------------------------------------------------

/**
 * Records the global variables that the members read or write.
 *
 * A global variable belongs to no type: it stands at the file scope of a
 * package. The compiler is asked which variable a name stands for, so that
 * a local variable that hides a global one is not counted as an access of
 * it: in the code the local one wins, and the code is what is reported on.
 *
 * The access is counted as a reference as well: it is an attempt to bind a
 * name to a global variable of the model, and the attempt is counted
 * whether it succeeded or not. Here it always succeeds, because a name that
 * stands for nothing is not an access of a global.
 */
function recordGlobalAccesses(ctx) {
  const checker = ctx.checker;
  for (const member of ctx.members.values()) {
    if (!member.node || !member.node.body) {
      continue;
    }
    walkGlobals(ctx, checker, member);
  }
}

/**
 * The names of a body that stand for a global variable.
 *
 * The body is walked with the very tree the model is read from, so that the
 * node the compiler is asked about is the node the model knows.
 */
function walkGlobals(ctx, checker, member) {
  const visit = function (node) {
    if (ts.isIdentifier(node)) {
      handleGlobalAccess(ctx, checker, member, node);
    }
    ts.forEachChild(node, visit);
  };
  visit(member.node.body);
}

/**
 * A read or a write of a global variable.
 *
 * The name is looked for in the globals of the project and in the names the
 * imports of the file bind first: a name that neither of them carries is
 * not an access of a global. The compiler is then asked what the name
 * stands for, and only the variable that stands at the file scope of a
 * package is a global one. A name that stands for a local variable, for a
 * parameter or for a field of a type is not one.
 */
function handleGlobalAccess(ctx, checker, member, node) {
  const name = node.text;
  // A name that no global carries and that no import binds is not an access
  // of a global, and the compiler is not asked about it: the bodies of a
  // project hold far more names than the globals of the project.
  if (!ctx.globalNames.has(name) && !member.file.importedNames.has(name)) {
    return;
  }
  const symbol = symbolOf(checker, node);
  if (!symbol) {
    return;
  }
  const declarations = symbol.declarations || [];
  for (const declaration of declarations) {
    const global = ctx.globals.get(declaration);
    if (!global) {
      continue;
    }
    addGlobalAccess(ctx, member, global);
    return;
  }
}

/**
 * Records an access of a global variable.
 *
 * The same global read twice is one access, because the measures count the
 * globals a member reaches and not the number of the reads.
 */
function addGlobalAccess(ctx, member, global) {
  if (member.globalAccesses.indexOf(global.fqn) >= 0) {
    return;
  }
  member.globalAccesses.push(global.fqn);
  referenceType(ctx, REFERENCE_GLOBAL, member.file, global.fqn, true, member.startLine, true);
}

// ---------------------------------------------------------------------------
// The edges
// ---------------------------------------------------------------------------

/**
 * The kinds of edges of the model.
 *
 * Every edge points at an entity that the model holds, because an edge to
 * something the model does not hold cannot be measured. The access of a
 * global variable is an edge of its own kind, because the provider of a
 * global is a package and not a type.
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
    for (const global of member.globalAccesses) {
      ctx.relations.push({ kind: 'GLOBAL_ACCESS', from: member.fqn, to: global });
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
// The modifiers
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
 * TypeScript states the access level of a declaration with a keyword,
 * so the keyword is read from the modifiers that the compiler reports. A
 * declaration that states no keyword is public, because that is the default
 * of the language: everything that is not marked otherwise can be reached
 * from anywhere.
 *
 * JavaScript has no access levels at all, so what it knows is the scope
 * a declaration lives in, and not who may reach it. A member of a class
 * is read from everywhere the class itself is read, because the language
 * has nothing that hides it, so it is public. A declaration at the file
 * scope is bound to that file, so it stays at the package level, which is
 * the level of a declaration that states none.
 *
 * The scope of the declaration is told apart by the caller, because only
 * the caller knows where the declaration stands: a member of a class and
 * a declaration at the file scope are read from the same function.
 */
function visibilityOf(dialect, node, inClass) {
  if (!node) {
    return VISIBILITY_PACKAGE;
  }
  // A private field is written with a hash in front of its name, and the
  // language keeps it to the class that declares it, in both dialects.
  if (node.name && ts.isPrivateIdentifier(node.name)) {
    return VISIBILITY_PRIVATE;
  }
  if (!dialect.accessLevels) {
    return inClass ? VISIBILITY_PUBLIC : VISIBILITY_PACKAGE;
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
  // The default of TypeScript is a public declaration.
  return VISIBILITY_PUBLIC;
}
