package center

import (
	"example.com/project/callee1"
	"example.com/project/callee2"
	"example.com/project/callee3"
	"example.com/project/callee4"
	"example.com/project/callee5"
)

// Center is the schizophrenic module of the sample.
//
// Five packages use it (the five callers) and it uses five packages (the five
// callees), so ca = 5 and ce = 5 and its instability is one half. The criterion
// of the schizophrenic module is ca >= 5 and ce >= 5.
//
// The type holds five members and delegates none of them: the delegation
// count is zero and the member count is five, so the criterion of the middle
// man (nom >= 2 and delegations >= nom - 1) does not hold.
//
// Three of the five members read the state of the type, so three of the ten
// pairs of members are related and its cohesion is three tenths: the criterion
// of the schizophrenic class (tcc < 0.2 and client_classes > 2) does not hold
// either.

type Center struct {
	// The state that the three members that count read.
	counter int
}

// One calls the first three of the five packages the module uses.
func (c *Center) One(callee callee1.CalleeOne, second callee2.CalleeTwo, third callee3.CalleeThree) int {
	return callee.Value() + second.Amount() + third.Total()
}

// Two calls the fourth and the fifth of the five packages.
func (c *Center) Two(callee callee4.CalleeFour, other callee5.CalleeFive) int {
	return callee.Figure() + other.Count()
}

// Count counts the packages the module uses.
func (c *Center) Count() int {
	return c.counter + 5
}

// Size counts the packages that use the module.
func (c *Center) Size() int {
	return c.counter + 17
}

// Total counts the packages on both sides.
func (c *Center) Total() int {
	return c.counter + 23
}
