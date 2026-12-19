//! The config package of the reach program.

/// The budget of the program: the other package reads it.
pub const BUDGET: i32 = 10;

/// The settings of the program: the other package reads its state.
pub struct Settings {
    /// The rate that the other package reads.
    pub rate: i32,
}

/// The third twin: the two packages write the same lines.
pub struct TwinThree {
    /// The state of the twin.
    pub total: i32,
}

impl TwinThree {
    /// The body that the other twin writes as well.
    pub fn same(&self, amount: i32) -> i32 {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        total
    }
}
