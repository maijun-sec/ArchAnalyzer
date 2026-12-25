from .slots import PlainUser, SlotUser


class Reader:

    def read(self):
        return SlotUser.power + PlainUser.name