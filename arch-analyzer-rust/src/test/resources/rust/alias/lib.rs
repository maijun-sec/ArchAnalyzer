// The crate root of the sample.
//
// A type alias is a type of the project: the name it declares stands for
// another type, and the model holds it.

/// The number of the platform.
pub type Count = i32;

/// The pair of the project.
pub struct Pair {
    /// The first number of the pair.
    pub first: Count,
    /// The second number of the pair.
    pub second: Count,
}

/// The alias of the pair.
pub type Alias = Pair;

impl Pair {
    /// The sum of the two numbers of the pair.
    pub fn sum(&self) -> Count {
        self.first + self.second
    }
}

/// The number of the pair.
pub fn total(pair: Alias) -> Count {
    pair.first + pair.second
}

/// The sum of the numbers of a pair.
pub fn sum(pair: Alias) -> Count {
    pair.sum()
}
