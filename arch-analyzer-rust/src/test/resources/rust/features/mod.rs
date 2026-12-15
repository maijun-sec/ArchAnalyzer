//! The abilities of Rust that the other languages do not have.

/// A promise: a trait is a contract, and not an ancestor.
pub trait Drawable {
    /// Draws the value.
    fn draw(&self) -> usize;
}

/// A type that keeps the promise.
pub struct Canvas {
    /// The items of the canvas.
    items: Vec<String>,
}

/// The type that keeps the promise.
impl Drawable for Canvas {
    /// Draws the value.
    fn draw(&self) -> usize {
        self.items.len()
    }
}

/// A value of a promise: the type of the value is the trait itself.
pub fn draw_anything(value: &dyn Drawable) -> usize {
    value.draw()
}

/// A generic type: the type parameter is a known name of the package, and
/// not a type the project is missing.
pub struct Stack<T> {
    /// The items of the stack.
    items: Vec<T>,
}

/// The generic type.
impl<T> Stack<T> {
    /// Reads the number of the items.
    pub fn len(&self) -> usize {
        self.items.len()
    }

    /// Adds an item to the stack.
    pub fn push(&mut self, item: T) {
        self.items.push(item);
    }
}

/// A lifetime is not a type: it names the time of a borrow.
pub struct Holder<'a> {
    /// The value that is held.
    value: &'a str,
}

/// The lifetime.
impl<'a> Holder<'a> {
    /// Reads the value that is held.
    pub fn get(&self) -> &'a str {
        self.value
    }
}

/// The counter of the module: a static is a global variable.
pub static mut CALLS: u32 = 0;

/// Counts one more.
pub fn count() -> u32 {
    unsafe {
        CALLS += 1;
        CALLS
    }
}

/// A macro is a member of its module.
macro_rules! twice {
    ($value:expr) => {
        $value * 2
    };
}

/// Doubles a number with the macro of the module.
pub fn double(value: u32) -> u32 {
    twice!(value)
}

/// The arms of a match are the decision points.
pub fn classify(value: i32) -> i32 {
    match value {
        0 => 0,
        1..=9 => 1,
        _ => 2,
    }
}
