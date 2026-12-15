// The copier and the other type write the same block of lines.
//
// The block of nine lines is written three times: twice in the copier and
// once in the other type. The criterion of the duplication reads a block of
// five consecutive lines, so the copier holds eighteen duplicated lines out
// of the twenty-two lines of its two members: dup_lines = 18 and
// dup_ratio = 18 / 22.
//
// The three members carry three names of three different lengths, because
// the line of the declaration is part of the block: two members whose names
// have the same length would share the block of the declaration as well,
// and the count would be nineteen and not eighteen.

/// A type that writes the block of lines twice.
pub struct Copier;

impl Copier {
    /// Writes the block once.
    pub fn copy(&self, start: i32) -> i32 {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        eight
    }

    /// Writes the same block again.
    pub fn paste(&self, start: i32) -> i32 {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        eight
    }
}

/// A type that writes the block of the copier as well.
pub struct Other;

impl Other {
    /// Writes the block once.
    pub fn repeat(&self, start: i32) -> i32 {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        eight
    }
}
