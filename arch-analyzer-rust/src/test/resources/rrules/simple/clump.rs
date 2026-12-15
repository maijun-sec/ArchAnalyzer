// The name, the ratio and the size always travel together.
//
// The pair of the name and the ratio travels in four signatures, and so
// does the pair of the name and the size, so there are two groups of
// parameters. Every type that carries one of the groups whole has
// clump_params = 2, and the criterion of the rule is clump_params >= 2.

/// A name that travels with another type.
pub struct Name {
    /// The value of the name.
    pub value: i32,
}

/// A ratio that travels with another type.
pub struct Ratio {
    /// The value of the ratio.
    pub value: i32,
}

/// A size that travels with another type.
pub struct Size {
    /// The value of the size.
    pub value: i32,
}

/// A type that carries both groups in one signature.
pub struct Carrier;

impl Carrier {
    /// Takes the three types at once.
    pub fn carry(&self, name: &Name, ratio: &Ratio, size: &Size) -> i32 {
        name.value + ratio.value + size.value
    }
}

/// A type that carries the two groups, once each.
pub struct SourceOne;

impl SourceOne {
    /// Takes the pair of the name and the ratio.
    pub fn take(&self, name: &Name, ratio: &Ratio) -> i32 {
        name.value + ratio.value
    }

    /// Takes the pair of the name and the size.
    pub fn give(&self, name: &Name, size: &Size) -> i32 {
        name.value + size.value
    }
}

/// A second type that carries the two groups, once each.
pub struct SourceTwo;

impl SourceTwo {
    /// Takes the pair of the name and the ratio.
    pub fn take(&self, name: &Name, ratio: &Ratio) -> i32 {
        name.value + ratio.value
    }

    /// Takes the pair of the name and the size.
    pub fn give(&self, name: &Name, size: &Size) -> i32 {
        name.value + size.value
    }
}

/// A third type that carries the two groups, once each.
pub struct SourceThree;

impl SourceThree {
    /// Takes the pair of the name and the ratio.
    pub fn take(&self, name: &Name, ratio: &Ratio) -> i32 {
        name.value + ratio.value
    }

    /// Takes the pair of the name and the size.
    pub fn give(&self, name: &Name, size: &Size) -> i32 {
        name.value + size.value
    }
}
