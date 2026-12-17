"""The zone of the shop."""


class Zone:
    """A zone of the shop."""

    def __new__(cls, key):
        # The object that the method hands back is an instance of the
        # class, and the attribute written on it is an attribute of the
        # class.
        instance = object.__new__(cls)
        instance._key = key
        return instance

    @classmethod
    def build(cls, key):
        """Builds a zone of the key."""
        # The call builds an instance of the class, and the attributes
        # written on it are the instance attributes of the class.
        built = super().__new__(cls)
        built._file = key + ".txt"
        return built

    def key_of(self) -> str:
        """Gives the key of the zone."""
        return self._key

    def file_of(self) -> str:
        """Gives the file of the zone."""
        return self._file
