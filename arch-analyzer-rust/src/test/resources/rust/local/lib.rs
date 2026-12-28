// The crate root of the sample.
//
// A declaration that stands inside the body of a function is a declaration of
// the module that holds the function: a structure that the body declares, and
// a name that a use declaration in the body binds.

/// The number of the crate.
pub struct Number {
    /// The value of the number.
    pub value: i32,
}

/// Reads a number.
///
/// The structure is declared in the body of the function, and the name of
/// another crate is bound in the body as well.
pub fn read() -> i32 {
    /// The structure that the body declares.
    struct Local {
        /// The value of the local structure.
        value: i32,
    }

    /// The name comes from another crate.
    use core::marker::PhantomData;

    /// The value is a phantom of another crate.
    let _phantom: PhantomData;
    let _local = Local { value: 1 };
    1
}