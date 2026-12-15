// The two siblings write the same ten lines.
//
// The two types keep the same promise, so they are the children of it and
// their siblings: the duplication between them is the one of the siblings.
// The line of the declaration is the same as well, so eleven lines of each
// of them belong to the block: dup_lines = 11, dup_ratio = 11 / 12 and
// dup_lines_sibling = 11.

/// The promise the two types keep.
pub trait Base {
    /// Computes the block of ten lines.
    fn compute(&self, start: i32) -> i32;
}

/// A type that writes the same ten lines as its sibling.
pub struct SiblingOne;

impl Base for SiblingOne {
    /// Writes the block of ten lines.
    fn compute(&self, start: i32) -> i32 {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        let nine = eight + 1;
        nine
    }
}

/// A type that writes the same ten lines as its sibling.
pub struct SiblingTwo;

impl Base for SiblingTwo {
    /// Writes the block of ten lines.
    fn compute(&self, start: i32) -> i32 {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        let nine = eight + 1;
        nine
    }
}
