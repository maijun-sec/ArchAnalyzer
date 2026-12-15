//! The core of the program.

/// The base of the hierarchy: it holds the state.
pub struct Base {
    /// The state of the base.
    seed: i32,
}

/// The base of the hierarchy.
impl Base {
    /// Reads the state of the base: it is an accessor.
    pub fn value(&self) -> i32 {
        self.seed
    }
}

/// The middle of the hierarchy: Rust has no inheritance, so it holds the base.
pub struct Middle {
    /// The base the middle holds.
    base: Base,
}

/// The middle of the hierarchy.
impl Middle {
    /// Doubles the value of the base.
    pub fn twice(&self) -> i32 {
        self.base.value() * 2
    }
}

/// The leaf of the hierarchy: Rust has no inheritance, so it holds the middle.
pub struct Leaf {
    /// The middle the leaf holds.
    middle: Middle,
}

/// The leaf of the hierarchy.
impl Leaf {
    /// Quadruples the value of the base.
    pub fn quad(&self) -> i32 {
        self.middle.twice() * 2
    }
}

/// A contract.
pub trait Contract {
    /// The operation of the contract.
    fn contract(&self) -> i32;
}

/// The type that keeps the contract.
pub struct ContractImpl;

/// The type that keeps the contract.
impl Contract for ContractImpl {
    /// Keeps the contract.
    fn contract(&self) -> i32 {
        7
    }
}

/// An enumeration.
pub enum Color {
    /// The first colour.
    Red,
    /// The second colour.
    Green,
    /// The third colour.
    Blue,
}

/// The counter of the module: Rust has a variable at the scope of the module.
pub static mut TOTAL: i32 = 0;

/// The counter of the module.
pub struct Counter;

/// The counter of the module.
impl Counter {
    /// Counts one more.
    pub fn bump(&self) -> i32 {
        unsafe {
            TOTAL += 1;
            TOTAL
        }
    }
}

/// The recursion.
pub struct Recur;

/// The recursion.
impl Recur {
    /// The factorial: the member calls itself.
    pub fn fact(n: i32) -> i32 {
        if n <= 1 {
            return 1;
        }
        n * Recur::fact(n - 1)
    }
}

/// The type with two members of the same body.
pub struct Twin;

/// The type with two members of the same body.
impl Twin {
    /// The first one.
    pub fn one() -> i32 {
        let a = 1;
        let b = 2;
        let c = 3;
        let d = 4;
        let e = 5;
        a + b + c + d + e
    }

    /// The second one: the same body as the first one.
    pub fn two() -> i32 {
        let a = 1;
        let b = 2;
        let c = 3;
        let d = 4;
        let e = 5;
        a + b + c + d + e
    }
}
