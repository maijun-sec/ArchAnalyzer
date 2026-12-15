// A file the grammar reads without a problem.

pub struct Readable {
    pub value: u32,
}

pub fn helper(readable: &Readable) -> u32 {
    readable.value
}
