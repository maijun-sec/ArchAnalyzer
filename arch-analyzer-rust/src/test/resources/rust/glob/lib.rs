// The crate root of the sample.
//
// A macro invocation may hold the declarations of the module that holds
// it, and a glob hands out every name of a module: the crate root that
// writes `pub use inner::*;` holds the names of the module `inner` as
// its own.

/// The macro that declares the items of a module.
///
/// The macro takes the items and declares them.
macro_rules! declare_items {
    ($($item:item)*) => {
        $($item)*
    };
}

/// The module whose names the crate root hands out.
pub mod inner {
    /// The number of the inner module.
    pub struct Number {
        /// The value of the number.
        pub value: i32,
    }
}

/// Another module that declares a number of its own.
pub mod other {
    /// The number of the other module.
    pub struct Number {
        /// The value of the number.
        pub value: i32,
    }
}

/// The crate root declares the count with the macro.
///
/// The body of the invocation holds the declaration, and the frontend
/// reads the declarations of the body.
declare_items! {
    /// The count of the crate.
    pub struct Count {
        /// The value of the count.
        pub value: i32,
    }
}

/// The crate root hands out the names of the inner module.
pub use inner::*;

/// The deep module of the sample.
pub mod deep {
    /// Reads the value of a number.
    ///
    /// The name `Number` is the one the crate root hands out: it is the
    /// number of the module `inner`.
    pub fn read(number: Number) -> i32 {
        number.value
    }

    /// Reads the count of the crate.
    ///
    /// The name `Count` is the one the macro declares.
    pub fn count(count: Count) -> i32 {
        count.value
    }
}
