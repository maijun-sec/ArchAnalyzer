// The lonely trait is a promise that nobody keeps.
//
// is_interface = 1, fanin = 0 and nom = 1. The criterion of the rule is
// is_interface == 1 and fanin == 0 and nom >= 1.

/// A promise that nobody keeps.
pub trait Lonely {
    /// Reads something.
    fn read(&self) -> i32;
}
