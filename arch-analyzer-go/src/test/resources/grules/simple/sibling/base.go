package sibling

// Base is the interface the two types below embed.
//
// Go has no class to inherit from, but a type that embeds an interface is a
// child of it, so the two types that embed this one are its siblings.
type Base interface {
	// Work does the work.
	Work()
}
