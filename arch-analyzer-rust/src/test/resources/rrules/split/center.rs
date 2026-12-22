use crate::callee1::CalleeOne;
use crate::callee2::CalleeTwo;
use crate::callee3::CalleeThree;
use crate::callee4::CalleeFour;
use crate::callee5::CalleeFive;

/// The schizophrenic module of the sample.
/// 
/// Five packages use it (the five callers) and it uses five packages (the five
/// callees), so ca = 5 and ce = 5 and its instability is one half. The criterion
/// of the schizophrenic module is ca >= 5 and ce >= 5.
/// 
/// The type holds five members and delegates none of them: the delegation
/// count is zero and the member count is five, so the criterion of the middle
/// man (nom >= 2 and delegations >= nom - 1) does not hold.
/// 
/// Three of the five members read the state of the type, so three of the ten
/// pairs of members are related and its cohesion is three tenths: the criterion
/// of the schizophrenic class (tcc < 0.2 and client_classes > 2) does not hold either.

pub struct Center {
    /// The state that the three members that count read.
    counter: i32,
}

impl Center {

    /// The member that talks to the first three of the five packages the module uses.
    pub fn one(&self, callee: &CalleeOne, second: &CalleeTwo, third: &CalleeThree) -> i32 {
        callee.value() + second.amount() + third.total()
    }

    /// The member that talks to the fourth and the fifth of the five packages.
    pub fn two(&self, callee: &CalleeFour, other: &CalleeFive) -> i32 {
        callee.figure() + other.count()
    }

    /// The member that counts the packages the module uses.
    pub fn count(&self) -> i32 {
        self.counter + 5
    }

    /// The member that counts the packages that use the module.
    pub fn size(&self) -> i32 {
        self.counter + 17
    }

    /// The member that counts the packages on both sides.
    pub fn total(&self) -> i32 {
        self.counter + 23
    }

}

/// The abstract half of the schizophrenic module.
///
/// The module holds two types and one of them is abstract, so its abstraction is
/// one half; with an instability of one half the sum of the two is one and the
/// criterion of the stable abstraction principle does not hold.
///
/// The five callers use the contract, so it is not an abstraction nobody reaches.

pub trait CenterContract {
    /// The member that every implementation of the contract has to offer.
    fn contract(&self) -> i32;
}
