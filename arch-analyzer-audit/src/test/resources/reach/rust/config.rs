//! The config package of the reach program.

/// The budget of the program: the other package reads it.
pub const BUDGET: i32 = 10;

/// The settings of the program: the other package reads its state.
pub struct Settings {
    /// The rate that the other package reads.
    pub rate: i32,
}
