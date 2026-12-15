// The first concrete package that the unstable package depends on.
//
// The unstable package depends on this one and nobody depends on this one,
// so the instability of the package is zero.

/// A concrete type that the unstable package depends on.
pub struct One;

impl One {
    /// Returns one.
    pub fn one(&self) -> i32 {
        1
    }
}
