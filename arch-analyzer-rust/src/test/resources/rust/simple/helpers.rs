// The second module of the sample program.
//
// The crate root calls into it, and it holds a union and a function that
// returns a value of the standard library.

/// A value that is either a number or a flag.
pub union Value {
    /// The number.
    pub number: i32,
    /// The flag.
    pub flag: bool,
}

/// The greeting of the program.
pub fn greeting(name: &str) -> String {
    format!("hello {}", name)
}
