// The sample of the chains of calls.
//
// The member `walk` walks a chain of six calls: the reading of the
// attribute `leaf` is not a link of the chain, for it is not a call, and
// the five calls of `next` and the one of `value` are the six links of
// it. The chain is written from the receiver of the chain to the outermost
// call, so the five `next` come first and the `value` comes last.
//
// The member `apart` makes two calls that stand on their own: neither of
// them is made on the result of the other, so there is no chain.
//
// The member `unknown` makes a call whose receiver type is not written
// down: the type of the variable `leaf` is not written, so the call
// reaches no member of the project and no chain is recorded.
//
// The member `broken` walks a chain whose second link cannot be resolved:
// the type the first link returns is not a type of the project, so the
// whole chain is left out.
//
// The member `plain` walks a chain whose first link is a call made by its
// path: a call by its path is a link of the chain as well.

/// The type the chain walks over.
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

/// Makes a leaf: a call made by its path is a link of a chain as well.
fn make_leaf() -> Leaf {
    Leaf { value: 0 }
}

/// The type that walks the chains.
pub struct Chained {
    leaf: Leaf,
    other: Leaf,
}

impl Chained {
    /// Walks the chain of six calls.
    pub fn walk(&self) -> i32 {
        self.leaf.next().next().next().next().next().value()
    }

    /// Makes two calls that stand on their own.
    pub fn apart(&self) -> i32 {
        self.leaf.value() + self.other.value()
    }

    /// Makes a call whose receiver type is not written down.
    pub fn unknown(&self) -> i32 {
        let leaf = self.make();
        leaf.value()
    }

    /// Makes a leaf: the type of the value is not written down at the
    /// call site of `unknown`.
    fn make(&self) -> Leaf {
        Leaf { value: 0 }
    }

    /// Walks a chain whose second link cannot be resolved.
    pub fn broken(&self) -> i32 {
        self.count().value()
    }

    /// Walks a chain whose first link is a call made by its path.
    pub fn plain(&self) -> i32 {
        make_leaf().value()
    }

    /// Counts: the type it returns is not one of the project.
    fn count(&self) -> i32 {
        0
    }
}
