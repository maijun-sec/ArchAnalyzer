//! The application of the program.

use crate::audit::core::{Contract, Counter};

/// The type that uses the other module.
pub struct App;

/// The type that uses the other module.
impl App {
    /// Calls into the counter and into the contract.
    /// The word `use` is a keyword of Rust, so the member is written with
    /// a raw identifier: `r#use` is the name `use`.
    pub fn r#use(counter: &Counter, contract: &dyn Contract) -> i32 {
        counter.bump() + contract.contract()
    }
}
