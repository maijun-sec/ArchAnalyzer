// The shared data is read all over the place.
//
// Three attributes, and two of them are read by three other types:
// noa = 3 and shared_attributes = 2. The criterion of the rule is
// shared_attributes >= 2 and noa >= 3.

/// The data that is read all over the place.
pub struct Shared {
    /// The first attribute.
    pub first: i32,
    /// The second attribute.
    pub second: i32,
    /// The third attribute.
    pub third: i32,
}

/// A reader of the two first attributes of the shared data.
pub struct Reader1;

impl Reader1 {
    /// Reads the two attributes.
    pub fn read(&self, shared: &Shared) -> i32 {
        shared.first + shared.second
    }
}

/// A second reader of the two first attributes of the shared data.
pub struct Reader2;

impl Reader2 {
    /// Reads the two attributes.
    pub fn read(&self, shared: &Shared) -> i32 {
        shared.first + shared.second
    }
}

/// A third reader of the two first attributes of the shared data.
pub struct Reader3;

impl Reader3 {
    /// Reads the two attributes.
    pub fn read(&self, shared: &Shared) -> i32 {
        shared.first + shared.second
    }
}
