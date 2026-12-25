class SlotUser:
    """The slots of a class may be written as a mapping."""

    __slots__ = {'power': 'measured in kilowatts',
                 'distance': 'measured in kilometers'}


class PlainUser:
    """The slots of a class may be written as a tuple."""

    __slots__ = ('name', 'size')