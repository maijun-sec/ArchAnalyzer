//! The app of the facets program.
//!
//! The three readers take the same pair of parameters, they read the data of
//! a type of the other package, and the caller fills their parameters.

use crate::core::Counter;
use crate::core::Helper;

/// The first of the three readers: they take the same pair of parameters.
pub struct ReaderOne;

impl ReaderOne {
    /// Reads the state of the helper of the other package.
    pub fn read(&self, helper: &Helper, counter: &Counter) -> i32 {
        helper.one + helper.two + helper.three
    }
}

/// The second of the three readers.
pub struct ReaderTwo;

impl ReaderTwo {
    /// Reads the state of the helper of the other package.
    pub fn read(&self, helper: &Helper, counter: &Counter) -> i32 {
        helper.one + helper.two + helper.three
    }
}

/// The third of the three readers.
pub struct ReaderThree;

impl ReaderThree {
    /// Reads the state of the helper of the other package.
    pub fn read(&self, helper: &Helper, counter: &Counter) -> i32 {
        helper.one + helper.two + helper.three
    }
}

/// The caller that fills the parameters of the readers.
pub struct Caller;

impl Caller {
    /// Calls the three readers with a helper and with a counter.
    pub fn call(&self) -> i32 {
        let helper = Helper { one: 1, two: 2, three: 3 };
        let counter = Counter { count: 0 };
        let one = ReaderOne;
        let two = ReaderTwo;
        let three = ReaderThree;
        one.read(&helper, &counter) + two.read(&helper, &counter) + three.read(&helper, &counter)
    }
}
