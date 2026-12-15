//! The core of the reach program.
//!
//! The program holds the twelve features that the two other programs of the
//! audit do not reach: a chain of calls, a group of parameters that travel
//! together, a type that takes its data from another package, two types that
//! write the same lines, a function at the scope of the module and a global
//! variable of another package.
//!
//! Rust has no class inheritance and no static member of a type, so two of
//! the features of the other languages are not in this program: the measure
//! `INHERITED_USED` and the measure `NSTATIC` stand at zero here, and the
//! reason is the language and not the tool.

use crate::config::BUDGET;
use crate::config::Settings;

/// The base of the hierarchy: it holds the state that the middle reads.
pub struct Base {
    /// The state of the base.
    pub total: i32,
}

impl Base {
    /// Reads the state of the base.
    pub fn value(&self, amount: i32) -> i32 {
        self.total + amount
    }
}

/// The middle: it reads the state of the type it holds.
pub struct Middle {
    /// The base the middle reads.
    pub base: Base,
}

impl Middle {
    /// Reads the state of the base.
    pub fn use_state(&self, amount: i32) -> i32 {
        self.base.total + amount
    }
}

/// The first of the two twins: they write the same lines.
pub struct TwinOne {
    /// The state of the twins.
    pub total: i32,
}

impl TwinOne {
    /// The body that the other twin writes as well.
    pub fn same(&self, amount: i32) -> i32 {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        total
    }
}

/// The second of the two twins.
pub struct TwinTwo {
    /// The state of the twins.
    pub total: i32,
}

impl TwinTwo {
    /// The body that the other twin writes as well.
    pub fn same(&self, amount: i32) -> i32 {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        total
    }
}

/// The registry: three types read its state.
pub struct Registry {
    /// The state that three types read.
    pub count: i32,
}

impl Registry {
    /// Hands the registry over.
    pub fn next(&self) -> &Registry {
        self
    }

    /// Reads the state of the registry.
    pub fn read(&self) -> i32 {
        self.count
    }
}

/// The first reader of the shared state.
pub struct ReaderOne;

impl ReaderOne {
    /// Reads the state of the registry.
    pub fn read(registry: &Registry, settings: &Settings) -> i32 {
        registry.count
    }
}

/// The second reader of the shared state.
pub struct ReaderTwo;

impl ReaderTwo {
    /// Reads the state of the registry.
    pub fn read(registry: &Registry, settings: &Settings) -> i32 {
        registry.count
    }
}

/// The third reader of the shared state.
pub struct ReaderThree;

impl ReaderThree {
    /// Reads the state of the registry.
    pub fn read(registry: &Registry, settings: &Settings) -> i32 {
        registry.count
    }
}

/// The chain: a call made on the result of another call.
pub struct Chain;

impl Chain {
    /// The chain of calls.
    pub fn run(registry: &Registry) -> i32 {
        registry.next().read()
    }
}

/// The reader of the data of the other package.
pub struct Reader;

impl Reader {
    /// Reads the rate of the settings and the budget of the other package.
    pub fn read(settings: &Settings) -> i32 {
        settings.rate + BUDGET
    }
}

/// A function at the scope of the module.
pub fn helper(amount: i32) -> i32 {
    amount + 1
}
