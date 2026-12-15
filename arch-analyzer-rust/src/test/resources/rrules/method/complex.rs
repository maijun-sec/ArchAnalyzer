// The complex type holds a method with twenty-one decisions.
//
// Every line adds one, so the complexity is twenty-two. The criterion of
// the rule is cyclo > 20.

/// A type that holds a method with twenty-one decisions.
pub struct ComplexOne;

impl ComplexOne {
    /// The complex method.
    pub fn complex(&self, value: i32) -> i32 {
        let mut result = value;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        if result > 3 {
            result = result + 1;
        }
        if result > 4 {
            result = result + 1;
        }
        if result > 5 {
            result = result + 1;
        }
        if result > 6 {
            result = result + 1;
        }
        if result > 7 {
            result = result + 1;
        }
        if result > 8 {
            result = result + 1;
        }
        if result > 9 {
            result = result + 1;
        }
        if result > 10 {
            result = result + 1;
        }
        if result > 11 {
            result = result + 1;
        }
        if result > 12 {
            result = result + 1;
        }
        if result > 13 {
            result = result + 1;
        }
        if result > 14 {
            result = result + 1;
        }
        if result > 15 {
            result = result + 1;
        }
        if result > 16 {
            result = result + 1;
        }
        if result > 17 {
            result = result + 1;
        }
        if result > 18 {
            result = result + 1;
        }
        if result > 19 {
            result = result + 1;
        }
        if result > 20 {
            result = result + 1;
        }
        result
    }
}
