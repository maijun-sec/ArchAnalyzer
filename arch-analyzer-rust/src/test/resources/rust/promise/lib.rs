// The crate root of the sample.
//
// A promise is written with the module it belongs to: the trait that a
// value promises is named after the module the trait is written in.

use std::fmt;

/// The number of the crate.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

/// Reads a number.
pub fn read_number(number: &Number) -> i32 {
    number.value
}

/// Reads a value that promises to be printable.
///
/// The promise is written with the module it belongs to.
pub fn read(value: impl fmt::Display) -> i32 {
    1
}