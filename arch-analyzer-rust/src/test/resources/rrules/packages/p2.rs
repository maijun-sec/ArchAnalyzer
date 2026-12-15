// The second concrete package that the unstable package depends on.
//
// The unstable package depends on this one and nobody depends on this one,
// so the instability of the package is zero.

/// A concrete type that the unstable package depends on.
pub struct Two;

impl Two {
    /// Returns two.
    pub fn two(&self) -> i32 {
        2
    }
}
