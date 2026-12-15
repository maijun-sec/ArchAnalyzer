use crate::right::Right;

// The left half of a cycle.
//
// This module depends on the other one and the other one depends on this
// one, so the graph of the packages holds a cycle of two packages.

/// One half of a cycle.
pub struct Left {
    counter: i32,
}

impl Left {
    /// Calls the other half.
    pub fn call(&mut self, right: &Right) -> i32 {
        self.counter = self.counter + 1;
        right.value(self.counter)
    }

    /// Returns the value of the left half.
    pub fn value(&self, argument: i32) -> i32 {
        argument + self.counter
    }
}
