use crate::p1::One;
use crate::p2::Two;

// The unstable package depends on two packages and one package depends on
// it.
//
// The instability of the package is two thirds, and the package is not
// abstract: the distance between the abstractness and the instability is
// one third, and the criterion of the rule is abs(a + if - 1) > 0.3.
//
// The unstable package holds the two concrete packages as fields: Rust has
// no class inheritance, so that is a composition and not an inheritance.

/// The unstable package.
pub struct Unstable {
    /// The first concrete package the unstable one holds.
    first: One,
    /// The second concrete package the unstable one holds.
    second: Two,
}

impl Unstable {
    /// Calls the first concrete package.
    pub fn one(&self) -> i32 {
        self.first.one()
    }

    /// Calls the second concrete package.
    pub fn two(&self) -> i32 {
        self.second.two()
    }
}
