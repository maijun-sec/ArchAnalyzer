// The chain of the promises is three deep.
//
// The chain of the promises of this file is four deep: the deepest promise
// promises three of its own and the promise of the one above it. The
// criterion of the distorted hierarchy is dit > 2, and the depth of a
// promise is the number of the promises above it plus one: the third
// promise is three deep and the fourth one is four deep, so the rule fires
// on the two of them.
//
// The tree of the classes of Rust is empty, for Rust has no class
// inheritance at all: the promise a type keeps is not an ancestor, so the
// depth of the type that keeps the deepest promise is one and the number
// of its ancestors is zero.
//
// The type that keeps the deepest promise holds four of the promised
// members and adds none of its own: noi = 4 and nnew = 0. It is not a
// tradition breaker, because the criterion of Rust looks at the promises
// alone: a type that keeps a promise and has no member of its own is the
// most ordinary way of writing Rust, because a trait is a promise the type
// keeps and not an ancestor it inherits from.

/// The root of the chain of the promises.
pub trait Level0 {
    /// Does nothing.
    fn zero(&self) -> i32;
}

/// A promise that adds one promise to the one below it.
pub trait Level1: Level0 {
    /// Does nothing.
    fn one(&self) -> i32;
}

/// A promise that adds one promise to the one below it.
pub trait Level2: Level1 {
    /// Does nothing.
    fn two(&self) -> i32;
}

/// The deepest promise of the chain.
pub trait Level3: Level2 {
    /// Does nothing.
    fn three(&self) -> i32;
}

/// The type that keeps the deepest promise of the chain.
pub struct Holder {
    counter: i32,
}

impl Level0 for Holder {
    /// Reads the counter of the holder.
    fn zero(&self) -> i32 {
        self.counter
    }
}

impl Level1 for Holder {
    /// Does nothing.
    fn one(&self) -> i32 {
        0
    }
}

impl Level2 for Holder {
    /// Does nothing.
    fn two(&self) -> i32 {
        0
    }
}

impl Level3 for Holder {
    /// Does nothing.
    fn three(&self) -> i32 {
        0
    }
}
