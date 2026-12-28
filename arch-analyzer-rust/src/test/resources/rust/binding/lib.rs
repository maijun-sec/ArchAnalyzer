// The crate root of the sample.
//
// A use declaration binds a name, and the name stands for the thing the
// declaration names. The name may be bound in another module, and the name
// it is bound to in turn may come from another crate.

/// The number of the crate.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

/// The module that binds a name of another crate.
pub mod inner {
    /// The name comes from another crate.
    pub use core::marker::PhantomData;

    /// The number of the crate, bound by a name of its own.
    use {Number};

    /// Reads the value of a number.
    ///
    /// The name `Number` stands for the number of the crate root.
    pub fn read(number: Number) -> i32 {
        number.value
    }
}

/// The module that takes the names of the inner module.
pub mod user {
    /// The names of the inner module.
    pub use crate::inner::*;

    /// Reads the value of a phantom.
    ///
    /// The name `PhantomData` stands for the name the inner module binds,
    /// and that name comes from another crate.
    pub fn read(phantom: PhantomData) -> i32 {
        0
    }
}
