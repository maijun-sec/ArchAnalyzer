// The intensive type calls the twelve operations of three types.
//
// external_calls = 12 and external_types = 3. The criterion of the rule is
// external_calls > 10 and external_types <= 3: the method calls a large
// number of the operations of other types, and those calls concentrate in
// three classes.

/// One of the three types whose operations the method calls.
pub struct First;

impl First {
    /// The first operation.
    pub fn one(&self) -> i32 {
        1
    }

    /// The second operation.
    pub fn two(&self) -> i32 {
        2
    }

    /// The third operation.
    pub fn three(&self) -> i32 {
        3
    }

    /// The fourth operation.
    pub fn four(&self) -> i32 {
        4
    }
}

/// A second type whose operations the method calls.
pub struct Second;

impl Second {
    /// The first operation.
    pub fn one(&self) -> i32 {
        1
    }

    /// The second operation.
    pub fn two(&self) -> i32 {
        2
    }

    /// The third operation.
    pub fn three(&self) -> i32 {
        3
    }

    /// The fourth operation.
    pub fn four(&self) -> i32 {
        4
    }
}

/// A third type whose operations the method calls.
pub struct Third;

impl Third {
    /// The first operation.
    pub fn one(&self) -> i32 {
        1
    }

    /// The second operation.
    pub fn two(&self) -> i32 {
        2
    }

    /// The third operation.
    pub fn three(&self) -> i32 {
        3
    }

    /// The fourth operation.
    pub fn four(&self) -> i32 {
        4
    }
}

/// A type with three operations only: the method that calls them makes too
/// few calls to be an intensive coupling.
pub struct Sparse;

impl Sparse {
    /// The first operation.
    pub fn one(&self) -> i32 {
        1
    }

    /// The second operation.
    pub fn two(&self) -> i32 {
        2
    }

    /// The third operation.
    pub fn three(&self) -> i32 {
        3
    }
}

/// A type that calls the twelve operations of three types.
pub struct Intensive;

impl Intensive {
    /// Adds up the operations of the three types.
    pub fn total(&self, first: &First, second: &Second, third: &Third) -> i32 {
        first.one() + first.two() + first.three() + first.four()
            + second.one() + second.two() + second.three() + second.four()
            + third.one() + third.two() + third.three() + third.four()
    }

    /// Calls three operations of one type: too few calls to be an intensive
    /// coupling, even though they are of the same type.
    pub fn sparse(&self, sparse: &Sparse) -> i32 {
        sparse.one() + sparse.two() + sparse.three()
    }
}
