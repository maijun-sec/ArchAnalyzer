use crate::left::Left;

// The right half of a cycle.
//
// The two modules call each other, which is what a cycle of the graph of
// the packages is made of.

/// The other half of a cycle.
pub struct Right {
    counter: i32,
}

impl Right {
    /// Calls the other half.
    pub fn call(&mut self, left: &Left) -> i32 {
        self.counter = self.counter + 1;
        left.value(self.counter)
    }

    /// Returns the value of the right half.
    pub fn value(&self, argument: i32) -> i32 {
        argument + self.counter
    }
}
