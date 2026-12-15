use std::collections::HashMap;
use std::fmt;

/// A type that Rust exports with `pub`.
pub struct Holder {
    /// The state of the type.
    pub value: i32,
}