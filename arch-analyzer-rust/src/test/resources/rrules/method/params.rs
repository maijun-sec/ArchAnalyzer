// The many parameters type holds a method with six parameters.
//
// nparam = 6, and the criterion of the rule is nparam > 4. The receiver of
// a member of Rust is not a parameter, so the six parameters are the six the
// signature writes.

/// A type that holds a method with six parameters.
pub struct ManyParameters;

impl ManyParameters {
    /// Adds up the six parameters.
    pub fn combine(&self, one: i32, two: i32, three: i32, four: i32, five: i32, six: i32) -> i32 {
        one + two + three + four + five + six
    }
}
