"""The constructs that are decision points."""


class Decisions:

    def guarded(self, value, other):
        if value > 0 and other > 0:
            return value
        return other

    def chosen(self, value):
        return 1 if value > 0 else 0

    def counted(self, value):
        match value:
            case 1:
                return 10
            case 2:
                return 20
            case _:
                return 0

    def guarded_by_try(self, value):
        try:
            if value < 0:
                raise ValueError("negative")
            return value
        except ValueError:
            return -1
        except Exception:
            return -2
