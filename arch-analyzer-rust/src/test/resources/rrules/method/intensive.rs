// The intensive type reaches into three types and into twelve attributes.
//
// atfd = 12 and fdp = 3. The criterion of the rule is atfd > 10 and
// fdp <= 3, and the method is a feature envy as well, because it reads
// nothing of its own type.

/// One of the three types whose state the method reaches into.
pub struct First {
    /// The first attribute.
    pub one: i32,
    /// The second attribute.
    pub two: i32,
    /// The third attribute.
    pub three: i32,
    /// The fourth attribute.
    pub four: i32,
}

/// A second type whose state the method reaches into.
pub struct Second {
    /// The first attribute.
    pub one: i32,
    /// The second attribute.
    pub two: i32,
    /// The third attribute.
    pub three: i32,
    /// The fourth attribute.
    pub four: i32,
}

/// A third type whose state the method reaches into.
pub struct Third {
    /// The first attribute.
    pub one: i32,
    /// The second attribute.
    pub two: i32,
    /// The third attribute.
    pub three: i32,
    /// The fourth attribute.
    pub four: i32,
}

/// A type that reaches into three types and into twelve attributes.
pub struct Intensive;

impl Intensive {
    /// Adds up the attributes of the three types.
    pub fn total(&self, first: &First, second: &Second, third: &Third) -> i32 {
        first.one + first.two + first.three + first.four
            + second.one + second.two + second.three + second.four
            + third.one + third.two + third.three + third.four
    }
}
