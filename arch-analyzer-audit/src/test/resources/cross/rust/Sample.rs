//! The Rust side of the pair of samples that the cross language test compares.
//!
//! The structure carries the same members, the same statements and the same
//! control structures as its Java counterpart, so that every measure that does
//! not depend on the conventions of a language has to come out equal.
//!
//! The sample is given a collaborator, calls into it and reads its state.
//! That is the coupling the two languages have to count the same way.

/// The sample: the type that holds the state and counts.
pub struct Sample {
    counter: i32,
    other: i32,
}

impl Sample {
    /// Adds two numbers and counts the state of the sample.
    pub fn run(&mut self, helper: &mut Helper, first: i32, second: i32, third: i32) -> i32 {
        let mut result = 0;
        if first > 0 {
            if second > 0 {
                result = first + second;
            } else {
                result = first - second;
            }
        } else {
            result = 0;
        }
        result = result + self.counter;
        result = result + helper.add(third);
        result = result + helper.total;
        result
    }

    /// Counts one more.
    pub fn step(&mut self) {
        self.counter = self.counter + 1;
    }
}

/// The collaborator of the sample: the type the sample calls into and whose
/// state it reads.
pub struct Helper {
    total: i32,
}

impl Helper {
    /// Counts one more and returns the total.
    pub fn add(&mut self, amount: i32) -> i32 {
        self.total = self.total + amount;
        self.total
    }
}
