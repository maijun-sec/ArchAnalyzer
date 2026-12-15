use crate::unstable::Unstable;

// The stable package depends on the unstable one and three packages
// depend on it.
//
// The instability of the package is a quarter, and the package is not
// abstract: the distance between the abstractness and the instability is
// three quarters, and the criterion of the rule is abs(a + if - 1) > 0.3.
// The package also depends on a package that is just as unstable as it is,
// which is the criterion of the unstable dependencies.
//
// The stable package holds the unstable one as a field: Rust has no class
// inheritance, so that is a composition and not an inheritance.

/// The stable package.
pub struct Stable {
    /// The unstable package the stable one holds.
    unstable: Unstable,
}

impl Stable {
    /// Calls the unstable package.
    pub fn one(&self) -> i32 {
        self.unstable.one()
    }
}
