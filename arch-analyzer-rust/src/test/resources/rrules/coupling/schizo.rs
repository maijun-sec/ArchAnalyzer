// The schizophrenic type talks to eleven different types.
//
// The coupling counts the type that calls it as well, so cbo = 12, and it
// owns no attribute of its own: tcc = 0. The criterion of the rule is
// tcc < 0.2 and cbo > 10.


/// The helper number 1.
pub struct HelperOne;

impl HelperOne {
    /// Returns 1.
    pub fn one(&self) -> i32 {
        1
    }
}

/// The helper number 2.
pub struct HelperTwo;

impl HelperTwo {
    /// Returns 2.
    pub fn one(&self) -> i32 {
        2
    }
}

/// The helper number 3.
pub struct HelperThree;

impl HelperThree {
    /// Returns 3.
    pub fn one(&self) -> i32 {
        3
    }
}

/// The helper number 4.
pub struct HelperFour;

impl HelperFour {
    /// Returns 4.
    pub fn one(&self) -> i32 {
        4
    }
}

/// The helper number 5.
pub struct HelperFive;

impl HelperFive {
    /// Returns 5.
    pub fn one(&self) -> i32 {
        5
    }
}

/// The helper number 6.
pub struct HelperSix;

impl HelperSix {
    /// Returns 6.
    pub fn one(&self) -> i32 {
        6
    }
}

/// The helper number 7.
pub struct HelperSeven;

impl HelperSeven {
    /// Returns 7.
    pub fn one(&self) -> i32 {
        7
    }
}

/// The helper number 8.
pub struct HelperEight;

impl HelperEight {
    /// Returns 8.
    pub fn one(&self) -> i32 {
        8
    }
}

/// The helper number 9.
pub struct HelperNine;

impl HelperNine {
    /// Returns 9.
    pub fn one(&self) -> i32 {
        9
    }
}

/// The helper number 10.
pub struct HelperTen;

impl HelperTen {
    /// Returns 10.
    pub fn one(&self) -> i32 {
        10
    }
}

/// The helper number 11.
pub struct HelperEleven;

impl HelperEleven {
    /// Returns 11.
    pub fn one(&self) -> i32 {
        11
    }
}

/// The first of the two contracts the schizophrenic type fulfils: it
/// promises to forward the work to a helper.
pub trait ContractOne {

    /// Forwards the work to the helper number 1.
    fn contract_one(&self, helper: &HelperOne) -> i32;
}

/// The second contract the schizophrenic type fulfils.
pub trait ContractTwo {

    /// Forwards the work to the helper number 2.
    fn contract_two(&self, helper: &HelperTwo) -> i32;
}

/// The schizophrenic type.
pub struct Schizophrenic;

impl Schizophrenic {

    /// Forwards to the helper number 1.
    pub fn to_one(&self, helper: &HelperOne) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 2.
    pub fn to_two(&self, helper: &HelperTwo) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 3.
    pub fn to_three(&self, helper: &HelperThree) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 4.
    pub fn to_four(&self, helper: &HelperFour) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 5.
    pub fn to_five(&self, helper: &HelperFive) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 6.
    pub fn to_six(&self, helper: &HelperSix) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 7.
    pub fn to_seven(&self, helper: &HelperSeven) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 8.
    pub fn to_eight(&self, helper: &HelperEight) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 9.
    pub fn to_nine(&self, helper: &HelperNine) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 10.
    pub fn to_ten(&self, helper: &HelperTen) -> i32 {
        helper.one()
    }

    /// Forwards to the helper number 11.
    pub fn to_eleven(&self, helper: &HelperEleven) -> i32 {
        helper.one()
    }
}

impl ContractOne for Schizophrenic {

    /// Forwards the work to the helper number 1.
    fn contract_one(&self, helper: &HelperOne) -> i32 {
        helper.one()
    }
}

impl ContractTwo for Schizophrenic {

    /// Forwards the work to the helper number 2.
    fn contract_two(&self, helper: &HelperTwo) -> i32 {
        helper.one()
    }
}

/// The client that keeps the schizophrenic type from being a speculative
/// generality: it calls seven of the eleven members, so that four of them
/// are left uncalled.
pub struct SchizoClient;

impl SchizoClient {
    /// Calls seven of the members.
    pub fn call(&self, schizophrenic: &Schizophrenic) -> i32 {
        let mut result = 0;
        result = result + schizophrenic.to_one(&HelperOne);
        result = result + schizophrenic.to_two(&HelperTwo);
        result = result + schizophrenic.to_three(&HelperThree);
        result = result + schizophrenic.to_four(&HelperFour);
        result = result + schizophrenic.to_five(&HelperFive);
        result = result + schizophrenic.to_six(&HelperSix);
        result = result + schizophrenic.to_seven(&HelperSeven);
        result
    }
}

/// The second client of the schizophrenic type: it calls the three members
/// that the first client leaves alone.
pub struct SchizoClientTwo;

impl SchizoClientTwo {

    /// Calls three of the members.
    pub fn call(&self, schizophrenic: &Schizophrenic) -> i32 {
        let mut result = 0;
        result = result + schizophrenic.to_eight(&HelperEight);
        result = result + schizophrenic.to_nine(&HelperNine);
        result = result + schizophrenic.to_ten(&HelperTen);
        result
    }
}

/// The third client of the schizophrenic type: it calls the last member
/// that the first two clients leave alone.
pub struct SchizoClientThree;

impl SchizoClientThree {

    /// Calls the last member.
    pub fn call(&self, schizophrenic: &Schizophrenic) -> i32 {
        let mut result = 0;
        result = result + schizophrenic.to_eleven(&HelperEleven);
        result
    }
}
