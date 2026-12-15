// The forwarder only forwards.
//
// Both members call exactly one member of another type and touch no data:
// delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
// delegations >= nom - 1.

/// A type that only forwards.
pub struct Forwarder;

impl Forwarder {
    /// Forwards to the target.
    pub fn first(&self, target: &Target) -> i32 {
        target.one()
    }

    /// Forwards to the target as well.
    pub fn second(&self, target: &Target) -> i32 {
        target.two()
    }
}

/// The type the forwarder forwards to.
pub struct Target;

impl Target {
    /// Returns one.
    pub fn one(&self) -> i32 {
        1
    }

    /// Returns two.
    pub fn two(&self) -> i32 {
        2
    }
}
