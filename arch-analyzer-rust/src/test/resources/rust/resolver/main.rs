// The crate root of the sample of the resolver.
//
// It holds a structure, a trait, the implementation of the trait, a macro, a
// call into another module, a recursive function, and the reads and the
// writes of a field.

mod helper;
mod shapes;

use helper::scale;

/// A counter that keeps a value.
pub struct Counter {
    /// The value the counter keeps.
    pub value: i32,
}

/// Something that can be counted.
pub trait Countable {
    /// The value of the thing.
    fn value(&self) -> i32;

    /// The value of the thing, doubled.
    fn doubled(&self) -> i32 {
        self.value() * 2
    }
}

impl Counter {
    /// Adds a number to the value of the counter.
    pub fn add(&mut self, amount: i32) {
        self.value = self.value + amount;
    }

    /// The value of the counter, plus a number.
    pub fn plus(&self, amount: i32) -> i32 {
        self.value + amount
    }

    /// Adds a number to the counter and reads the result.
    pub fn increase(&mut self, amount: i32) -> i32 {
        self.add(amount);
        self.plus(amount)
    }
}

impl Countable for Counter {
    fn value(&self) -> i32 {
        self.value
    }
}

/// Doubles a number with a macro.
macro_rules! twice {
    ($value:expr) => {
        $value * 2
    };
}

/// The value of a counter, doubled.
pub fn doubled(counter: &Counter) -> i32 {
    counter.doubled()
}

/// The value of a counter, after two were added to it.
pub fn increased(counter: &mut Counter) -> i32 {
    counter.add(2);
    counter.value
}

/// A number of another module.
pub fn scaled(number: i32) -> i32 {
    scale(number)
}

/// A number, doubled with a macro.
pub fn doubled_number(number: i32) -> i32 {
    twice!(number)
}

/// Counts down from a number to zero.
pub fn countdown(number: i32) -> i32 {
    if number <= 0 {
        0
    } else {
        countdown(number - 1)
    }
}

/// The number of digits of a number.
///
/// The two calls reach the standard library, and the model of the project
/// holds none of them: the call is not bound to any member.
pub fn digits(number: i32) -> i32 {
    number.to_string().len() as i32
}
