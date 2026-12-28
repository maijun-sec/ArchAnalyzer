// The crate root of the sample.
//
// A name that an outer module declares is in scope in the inner modules:
// a child module sees the items of its parent without writing a path.

/// The number of the project.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

/// The inner module of the sample.
pub mod inner;

/// Another module that declares a number of its own.
pub mod other {
    /// The number of the other module.
    pub struct Number {
        /// The value of the number.
        pub value: i32,
    }
}
