package reader

import "example.com/project/source"

// Reader reads a global variable of another package.
//
// cross_package_global_accesses = 1, and the criterion of the rule is
// cross_package_global_accesses >= 1.
type Reader struct {
}

// Read reads the global variable.
func (r *Reader) Read() int {
	return source.Total
}
