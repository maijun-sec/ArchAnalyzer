package app

import "audit/core"

// App is the type that uses the other package.
type App struct{}

// Use calls into the counter and into the contract.
func (a *App) Use(counter *core.Counter, contract core.Contract) int {
	return counter.Bump() + contract.Contract()
}