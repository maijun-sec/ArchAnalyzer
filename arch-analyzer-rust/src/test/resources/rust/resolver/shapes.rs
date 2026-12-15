// The module that holds the shapes of the calls.
//
// A call that is made on a value whose receiver is a field of the enclosing
// type, a call that is made on a value whose receiver is a variable of the
// body, a call that is made on a trait object, a call that is made by its
// path and a call that reaches nothing.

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

/// The middle of the hierarchy: it holds the base.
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

/// The counter of the module.
pub struct Counter;

/// The counter of the module.
impl Counter {
    /// Counts one more.
    pub fn bump(&self) -> i32 {
        1
    }
}

/// The recursion.
pub struct Recur;

/// The recursion.
impl Recur {
    /// The factorial: the member calls itself by its path.
    pub fn fact(n: i32) -> i32 {
        if n <= 1 {
            1
        } else {
            n * Recur::fact(n - 1)
        }
    }
}

/// The application of the program.
pub struct App;

/// The application of the program.
impl App {
    /// Calls into the counter, into the contract and into the library.
    pub fn run(counter: &Counter, contract: &dyn Contract) -> i32 {
        counter.bump() + contract.contract() + number_of_digits(42)
    }
}

/// The number of digits of a number.
///
/// The two calls reach the standard library, and the model of the project
/// holds none of them.
pub fn number_of_digits(number: i32) -> i32 {
    number.to_string().len() as i32
}
