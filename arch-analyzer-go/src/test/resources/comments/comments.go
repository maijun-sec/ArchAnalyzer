package comments

// Limit is the largest count the project takes.
const Limit = 10

// Commented mentions the limit in a comment and nowhere else.
func Commented() int {
	// Limit is the limit of the project.
	return 0
}

// Quoted mentions the limit in a string and nowhere else.
func Quoted() string {
	return "Limit is the limit of the project"
}

// Real reads the limit.
func Real() int {
	return Limit
}
