// The file imports a type that it never uses.
//
// The use declaration binds the name "HashMap", and nothing of the file
// mentions it, so the frontend marks it as an import that nothing uses:
// unused_imports = 1. The criterion of the rule is unused_imports >= 1.

use std::collections::HashMap;

/// A type that owns the import that nothing uses.
pub struct Holder {
    /// The state of the type.
    pub count: u32,
}
