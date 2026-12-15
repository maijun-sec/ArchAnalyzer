// The child promise takes the promise of the parent over.
//
// A promise that promises what another promise promises and adds nothing of
// its own is a tradition breaker. The criterion of Rust looks at the
// promises alone: the child promise inherits the one promised member of its
// parent, so noi = 1; it writes none of its own, so nnew = 0; and it is a
// promise, so is_interface = 1. The criterion holds and the rule fires on
// it.

/// The promise whose behaviour the other one takes over.
pub trait Parent {
    /// Does the work.
    fn work(&self) -> i32;
}

/// The promise that takes the promise of the parent over.
pub trait Child: Parent {
}

/// The type that keeps the promise of the parent.
pub struct Worker;

impl Parent for Worker {
    /// Does the work.
    fn work(&self) -> i32 {
        0
    }
}
