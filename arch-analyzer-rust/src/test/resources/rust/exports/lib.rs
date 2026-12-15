//! The export mark of the types of Rust and the imports nothing uses.

use std::collections::HashMap;
use std::fmt;

/// A type that the other crates may use.
pub struct Exported {
    /// The state of the type.
    pub value: i32,
}

/// A type that the other crates may not use.
struct Hidden {
    value: i32,
}

/// A type that the crate may use and the other crates may not.
pub(crate) struct CrateOnly {
    value: i32,
}

/// An enumeration that the other crates may use.
pub enum Color {
    Red,
    Green,
}

/// A promise that the other crates may use.
pub trait Shape {
    fn area(&self) -> i32;
}

/// The area of a shape, with the import that nothing uses.
pub fn area(shape: &Shape) -> i32 {
    shape.area()
}
