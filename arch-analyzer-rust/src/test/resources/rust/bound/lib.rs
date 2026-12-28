// The crate root of the sample.
//
// A name that a use declaration binds comes from the crate the declaration
// names, even when the name is written with a module.

/// The number of the crate.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

/// The module that binds the name of another crate.
pub mod inner {
    /// The name comes from another crate.
    pub use core::marker::PhantomData;
}

/// Reads a number.
pub fn read_number(number: &Number) -> i32 {
    number.value
}

/// Reads a value of another crate.
///
/// The name is bound by a use declaration, and the binding tells where the
/// name comes from.
pub fn read_phantom(value: inner::PhantomData) -> i32 {
    0
}