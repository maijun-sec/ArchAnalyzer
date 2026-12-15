// A macro of the module, with the metavariables of the macro language.
macro_rules! twice {
    ($value:expr) => {
        $value + $value
    };
}

// A second macro, whose matcher holds a token tree of its own.
macro_rules! pick {
    (atom () $bail:tt {($($rhs:tt)+)} $op:tt) => {
        $crate::run($($rhs)+)
    };
}

pub struct Holder {
    pub value: u32,
}

pub fn read(holder: &Holder) -> u32 {
    twice!(holder.value)
}
