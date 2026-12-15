// The envious type cares more about the bag than about its own type.
//
// It reads six attributes of another type and none of its own: atfd = 6,
// fdp = 1 and laa = 0. The criterion of the rule is fdp <= 5 and
// atfd > 5 and laa < 0.333.

/// A bag that holds six numbers.
pub struct Bag {
    /// The first attribute.
    pub one: i32,
    /// The second attribute.
    pub two: i32,
    /// The third attribute.
    pub three: i32,
    /// The fourth attribute.
    pub four: i32,
    /// The fifth attribute.
    pub five: i32,
    /// The sixth attribute.
    pub six: i32,
}

/// A type that cares more about the bag than about its own type.
pub struct Envious;

impl Envious {
    /// Adds up the attributes of the bag.
    pub fn total(&self, bag: &Bag) -> i32 {
        bag.one + bag.two + bag.three + bag.four + bag.five + bag.six
    }
}
