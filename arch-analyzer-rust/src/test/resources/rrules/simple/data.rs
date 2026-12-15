// The carrier holds data and nothing else.
//
// Three attributes and one ordinary member: noa = 3, nom = 1 and
// nom_nonacc = 1. The criterion of the rule is noa >= 3 and
// nom_nonacc <= 2 and wmc_sub <= 3.

/// A type that holds data and nothing else.
pub struct Carrier {
    /// The first attribute.
    pub first: i32,
    /// The second attribute.
    pub second: i32,
    /// The third attribute.
    pub third: i32,
}

impl Carrier {
    /// Says how many things the carrier holds.
    pub fn describe(&self) -> i32 {
        3
    }
}
