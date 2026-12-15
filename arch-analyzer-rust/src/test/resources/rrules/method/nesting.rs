// The deeply nested type holds a method with four levels of nesting.
//
// max_nesting = 4, and the criterion of the rule is max_nesting >= 3.

/// A type that holds a method with four levels of nesting.
pub struct DeeplyNested;

impl DeeplyNested {
    /// Nests four levels deep.
    pub fn nested(&self, value: i32) -> i32 {
        if value > 0 {
            if value > 1 {
                if value > 2 {
                    if value > 3 {
                        return 4;
                    }
                }
            }
        }
        0
    }
}
