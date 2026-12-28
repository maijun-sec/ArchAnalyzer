// The crate root of the sample program.
//
// It holds a structure, an enumeration, a trait, an inherent implementation,
// a trait implementation, a module level static, a generic structure, a
// recursive function, two functions with the same body, two macros and a
// call into another module.

mod helpers;

use helpers::greeting;

/// A point in the plane.
pub struct Point {
    /// The horizontal coordinate.
    pub x: i32,
    /// The vertical coordinate.
    pub y: i32,
}

impl Point {
    /// The coordinate of the origin on the horizontal axis.
    pub const ORIGIN_X: i32 = 0;

    /// Builds a point.
    pub fn new(x: i32, y: i32) -> Point {
        Point { x, y }
    }

    /// The squared distance to the origin.
    pub fn norm(&self) -> i32 {
        self.x * self.x + self.y * self.y
    }
}

/// The state a machine can be in.
pub enum State {
    /// Nothing to do.
    Idle,
    /// Working on a job of a given size.
    Busy(i32),
    /// Working on a job that carries a name.
    Named { name: String },
}

/// Something that can be started.
pub trait Startable {
    /// Starts the thing and returns the work it did.
    fn start(&mut self) -> i32;

    /// Stops the thing.
    fn stop(&self) -> i32 {
        0
    }
}

impl Startable for Point {
    fn start(&mut self) -> i32 {
        self.norm()
    }
}

/// How many things the program has started.
pub static STARTS: i32 = 0;

/// A stack of values of any type.
pub struct Stack<T> {
    items: Vec<T>,
}

impl<T> Stack<T> {
    /// Pushes a value on the stack.
    pub fn push(&mut self, value: T) {
        self.items.push(value);
    }

    /// The number of values on the stack.
    pub fn len(&self) -> i32 {
        self.items.len() as i32
    }
}

/// Counts down from a number to zero.
pub fn countdown(n: i32) -> i32 {
    if n <= 0 {
        0
    } else {
        countdown(n - 1)
    }
}

/// The size of a state.
pub fn size_of(state: &State) -> i32 {
    match state {
        State::Idle => 0,
        State::Busy(value) => *value,
        State::Named { name } => name.len() as i32,
    }
}

/// The value of an option, or zero.
pub fn value_or_zero(value: Option<i32>) -> i32 {
    if let Some(inner) = value {
        inner
    } else {
        0
    }
}

/// The number of entries of a map of the standard library.
///
/// The map is a type of the standard library, and the model of the project
/// does not hold it: a name that is written with a module the project does
/// not hold is not a gap of the model.
pub fn entries(map: std::collections::HashMap<String, i32>) -> i32 {
    map.len() as i32
}

/// The same body as `twice_b`.
pub fn twice_a(value: i32) -> i32 {
    value * 2
}

/// The same body as `twice_a`.
pub fn twice_b(value: i32) -> i32 {
    value * 2
}

/// The greeting of the other module.
pub fn hello() -> String {
    greeting("world")
}

/// How many things the program has started.
pub fn starts() -> i32 {
    STARTS
}

/// The grade of a mark.
pub fn grade(mark: i32) -> i32 {
    if mark >= 90 {
        1
    } else if mark >= 50 {
        2
    } else {
        3
    }
}

/// The number of digits of a number.
pub fn digits(mut value: i32) -> i32 {
    let mut count = 0;
    while value > 0 {
        value /= 10;
        count += 1;
    }
    count
}

/// Whether a number is in a list of numbers.
pub fn contains(values: &[i32], needle: i32) -> bool {
    let mut found = false;
    for value in values {
        if *value == needle && !found {
            found = true;
        }
    }
    found
}

/// Whether a number is out of the range of the grades.
pub fn out_of_range(value: i32) -> bool {
    value < 0 || value > 100
}

/// The sum of the digits of a number, until the sum is one digit.
pub fn digital_root(mut value: i32) -> i32 {
    loop {
        let mut sum = 0;
        while value > 0 {
            sum += value % 10;
            value /= 10;
        }
        if sum < 10 {
            return sum;
        }
        value = sum;
    }
}

/// Joins two numbers with a tilde.
///
/// The body of this macro holds the repetition operator of the macros,
/// which the grammar of Rust cannot read: the frontend blanks it out before
/// the lexer sees the file.
macro_rules! join {
    ($first:expr ~ $rest:expr) => {
        $first + $rest
    };
}

/// Doubles a number.
macro_rules! double {
    ($value:expr) => {
        $value * 2
    };
}

/// Doubles a number with a macro.
pub fn twice_with_a_macro(value: i32) -> i32 {
    double!(value)
}
