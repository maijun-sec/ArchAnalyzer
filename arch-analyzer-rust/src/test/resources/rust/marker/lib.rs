// The crate root of the sample.
//
// A macro may write a marker of its own in the body of an invocation, and a
// type that is written with a list of arguments is named by the part that
// stands before the list.

/// The number of the crate.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

declare_types! {
    /// A type that the macro declares.
    pub struct Marked #full {
        /// The value of the marked type.
        pub value: i32,
    }

    /// Another type that the macro declares.
    pub struct AlsoMarked #full {
        /// The value of the marked type.
        pub value: i32,
    }
}

/// Reads the value of a marked type.
///
/// The type is declared by the macro, and the macro writes a marker of its
/// own in the body of the invocation.
pub fn read(marked: &Marked) -> i32 {
    marked.value
}

/// Reads the value of another marked type.
pub fn read_again(marked: &AlsoMarked) -> i32 {
    marked.value
}

/// Runs a function.
///
/// The type of the function is the trait that is written before the list of
/// the arguments.
pub fn run(f: impl FnOnce() -> i32) -> i32 {
    f()
}