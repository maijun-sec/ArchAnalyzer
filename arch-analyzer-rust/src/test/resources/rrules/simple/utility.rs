// The helpers hold only helpers.
//
// Three members and no attribute: nom = 3 and noa = 0. The criterion of the
// rule is nom >= 3 and noa == 0.

/// A type that holds only helpers.
pub struct Helpers;

impl Helpers {
    /// Returns one.
    pub fn one(&self) -> i32 {
        1
    }

    /// Returns two.
    pub fn two(&self) -> i32 {
        2
    }

    /// Returns three.
    pub fn three(&self) -> i32 {
        3
    }
}
