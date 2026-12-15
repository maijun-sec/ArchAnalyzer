// The holder holds the other type as a field.
//
// Rust has no class inheritance at all: a type that holds another type
// holds it as a field, and that is a composition and not an inheritance.
// The model records it as an access to the data of the type that holds it:
// the holder reads the field of its own type and the field of the type it
// holds, and the depth of the holder stays one and the number of its
// ancestors is zero.

/// A type that holds another type.
pub struct Holder {
    inner: Inner,
}

/// The type that the holder holds.
pub struct Inner {
    value: i32,
}

impl Holder {
    /// Reads the value of the type it holds.
    pub fn value(&self) -> i32 {
        self.inner.value
    }
}
