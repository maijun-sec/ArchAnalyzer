class Message:
    "A message of a mail."

    # The class holds the name of the iterator of the shop.
    from shop.iterators import walk

    def parts(self):
        return [part for part in self.walk()]
