//! The core of the facets program.
//!
//! The program holds the facets that the three other programs of the audit do
//! not reach: an accessor, an import that nothing uses, a type that is
//! abstract, a type that is an alias, a type whose data the other package
//! reads and a pair of parameters that travel together.
//!
//! Rust has no class inheritance, so the type that overrides the member of
//! its base is not in this program: the measure of the overridden members
//! stands at zero here, and the reason is the language and not the tool.

use std::collections::HashMap;

/// The type with the accessor: it reads its own state and nothing else.
pub struct Holder {
    /// The state of the type.
    pub state: i32,
}

impl Holder {
    /// Reads the state of the type: it is an accessor.
    pub fn value(&self) -> i32 {
        self.state
    }
}

/// The type that holds the data that the other package reads.
pub struct Helper {
    /// The first attribute that the readers read.
    pub one: i32,
    /// The second attribute that the readers read.
    pub two: i32,
    /// The third attribute that the readers read.
    pub three: i32,
}

/// The second type of the pair of parameters that travel together.
pub struct Counter {
    /// The state of the counter.
    pub count: i32,
}

/// The type that is abstract in the language that has abstract classes.
pub struct Sketch {
    /// The state of the sketch.
    pub mark: i32,
}

/// The type that is an alias in the language that has type aliases.
pub struct Alias {
    /// The state of the alias.
    pub value: i32,
}

/// The promise that the two twins keep: it is what makes them siblings.
pub trait Shape {
    /// The area of the shape.
    fn area(&self) -> i32;
}

/// The first of the two twins: they write the same lines.
pub struct Square {
    /// The state of the twin.
    pub size: i32,
}

impl Shape for Square {
    /// The body that the other twin writes as well.
    fn area(&self) -> i32 {
        let left = self.size + 1;
        let right = self.size + 2;
        let sum = left + right;
        let total = sum + self.size;
        total
    }
}

/// The second of the two twins.
pub struct Circle {
    /// The state of the twin.
    pub size: i32,
}

impl Shape for Circle {
    /// The body that the other twin writes as well.
    fn area(&self) -> i32 {
        let left = self.size + 1;
        let right = self.size + 2;
        let sum = left + right;
        let total = sum + self.size;
        total
    }
}
