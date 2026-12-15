use crate::source::TOTAL;

// The reader reads a global variable of another module.
//
// cross_package_global_accesses = 1, and the criterion of the rule is
// cross_package_global_accesses >= 1.

/// A reader of the global variable of the other module.
pub struct Reader;

impl Reader {
    /// Reads the global variable.
    pub fn read(&self) -> i32 {
        TOTAL
    }
}
