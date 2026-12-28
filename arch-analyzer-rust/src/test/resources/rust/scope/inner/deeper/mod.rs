// The deeper module of the sample.

/// Reads the value of a number.
///
/// The name `Number` is declared by the crate root, and it is in scope here
/// without a path.
pub fn read(number: Number) -> i32 {
    number.value
}
