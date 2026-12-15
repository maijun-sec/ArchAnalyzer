use crate::stable::Stable;

// The client number 3 depends on the stable package.
//
// The package depends on the stable one and nobody depends on it, so the
// instability of the package is one and the package is not abstract: the
// distance between the abstractness and the instability is zero.

/// The client number 3.
pub struct Client3;

impl Client3 {
    /// Calls the stable package.
    pub fn use_stable(&self, stable: &Stable) -> i32 {
        stable.one()
    }
}
