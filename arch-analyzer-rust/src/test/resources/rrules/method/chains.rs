// The chained type walks a chain of six calls.
//
// The reading of the attribute is not a link of the chain: the chain is
// built of the calls alone, so chain_length = 6, and the criterion of the
// rule is chain_length >= 5.
//
// The chain is written in the source, but the model of the frontend of Rust
// keeps no chain of calls, so the measure of the rule is zero and the
// criterion of the rule does not fire. The sample shows the code that would
// fire it.

/// The type the chain of calls walks over.
pub struct Leaf {
    value: i32,
}

impl Leaf {
    /// Returns the leaf itself.
    pub fn next(&self) -> &Leaf {
        self
    }

    /// Returns the value of the leaf.
    pub fn value(&self) -> i32 {
        self.value
    }
}

/// A type that walks a chain of six calls.
pub struct Chained {
    leaf: Leaf,
}

impl Chained {
    /// Walks the chain.
    pub fn length(&self) -> i32 {
        self.leaf.next().next().next().next().next().value()
    }
}
