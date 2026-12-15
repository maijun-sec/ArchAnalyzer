"""The excessive class and the targets it forwards to.

It talks to twenty-one different types and owns no attribute of its own:
cbo = 22 and tcc = 0. The criterion of the rule is tcc < 0.2 and cbo > 10,
and the criterion of the excessive coupling is cbo > 20.
"""


class TargetOne:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetTwo:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetThree:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetFour:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetFive:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetSix:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetSeven:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetEight:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetNine:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetTen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetEleven:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetTwelve:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetThirteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetFourteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetFifteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetSixteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetSeventeen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetEighteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetNineteen:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetTwenty:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class TargetTwentyOne:
    """One of the targets the excessive class forwards to."""

    def one(self) -> int:
        """The one operation of the target."""
        return 1


class Excessive:
    """The excessive class of the sample."""

    def toOne(self, target: TargetOne) -> int:
        """Forwards to the operation of the target number 1."""
        return target.one()

    def toTwo(self, target: TargetTwo) -> int:
        """Forwards to the operation of the target number 2."""
        return target.one()

    def toThree(self, target: TargetThree) -> int:
        """Forwards to the operation of the target number 3."""
        return target.one()

    def toFour(self, target: TargetFour) -> int:
        """Forwards to the operation of the target number 4."""
        return target.one()

    def toFive(self, target: TargetFive) -> int:
        """Forwards to the operation of the target number 5."""
        return target.one()

    def toSix(self, target: TargetSix) -> int:
        """Forwards to the operation of the target number 6."""
        return target.one()

    def toSeven(self, target: TargetSeven) -> int:
        """Forwards to the operation of the target number 7."""
        return target.one()

    def toEight(self, target: TargetEight) -> int:
        """Forwards to the operation of the target number 8."""
        return target.one()

    def toNine(self, target: TargetNine) -> int:
        """Forwards to the operation of the target number 9."""
        return target.one()

    def toTen(self, target: TargetTen) -> int:
        """Forwards to the operation of the target number 10."""
        return target.one()

    def toEleven(self, target: TargetEleven) -> int:
        """Forwards to the operation of the target number 11."""
        return target.one()

    def toTwelve(self, target: TargetTwelve) -> int:
        """Forwards to the operation of the target number 12."""
        return target.one()

    def toThirteen(self, target: TargetThirteen) -> int:
        """Forwards to the operation of the target number 13."""
        return target.one()

    def toFourteen(self, target: TargetFourteen) -> int:
        """Forwards to the operation of the target number 14."""
        return target.one()

    def toFifteen(self, target: TargetFifteen) -> int:
        """Forwards to the operation of the target number 15."""
        return target.one()

    def toSixteen(self, target: TargetSixteen) -> int:
        """Forwards to the operation of the target number 16."""
        return target.one()

    def toSeventeen(self, target: TargetSeventeen) -> int:
        """Forwards to the operation of the target number 17."""
        return target.one()

    def toEighteen(self, target: TargetEighteen) -> int:
        """Forwards to the operation of the target number 18."""
        return target.one()

    def toNineteen(self, target: TargetNineteen) -> int:
        """Forwards to the operation of the target number 19."""
        return target.one()

    def toTwenty(self, target: TargetTwenty) -> int:
        """Forwards to the operation of the target number 20."""
        return target.one()

    def toTwentyOne(self, target: TargetTwentyOne) -> int:
        """Forwards to the operation of the target number 21."""
        return target.one()


class ExcessiveClient:
    """The client that calls seventeen of the twenty-one members, so that four
    of them are left uncalled and the criterion of the speculative generality -
    five uncalled members - does not hold.
    """

    def use(self) -> int:
        """Calls seventeen of the members of the excessive class."""
        excessive = Excessive()
        result = 0
        result = result + excessive.toOne(TargetOne())
        result = result + excessive.toTwo(TargetTwo())
        result = result + excessive.toThree(TargetThree())
        result = result + excessive.toFour(TargetFour())
        result = result + excessive.toFive(TargetFive())
        result = result + excessive.toSix(TargetSix())
        result = result + excessive.toSeven(TargetSeven())
        result = result + excessive.toEight(TargetEight())
        result = result + excessive.toNine(TargetNine())
        result = result + excessive.toTen(TargetTen())
        result = result + excessive.toEleven(TargetEleven())
        result = result + excessive.toTwelve(TargetTwelve())
        result = result + excessive.toThirteen(TargetThirteen())
        result = result + excessive.toFourteen(TargetFourteen())
        result = result + excessive.toFifteen(TargetFifteen())
        result = result + excessive.toSixteen(TargetSixteen())
        result = result + excessive.toSeventeen(TargetSeventeen())
        return result
