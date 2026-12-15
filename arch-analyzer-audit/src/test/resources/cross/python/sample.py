"""The Python side of the pair of samples that the cross language test compares.

The class carries the same members, the same statements and the same
control structures as its Java counterpart, so that every measure that does
not depend on the conventions of a language has to come out equal.

The sample is given a collaborator, calls into it and reads its state. That is
the coupling the two languages have to count the same way.

The parameter of the collaborator carries its type in an annotation, because
Python does not say what the type of a parameter is otherwise. It is the
annotation that plays the role that the declared type plays in Java.
"""


class Sample:

    def __init__(self):
        self.counter = 0
        self.other = 0

    def run(self, helper: Helper, first: int, second: int, third: int):
        result = 0
        if first > 0:
            if second > 0:
                result = first + second
            else:
                result = first - second
        else:
            result = 0
        result = result + self.counter
        result = result + helper.add(third)
        result = result + helper.total
        return result

    def step(self):
        self.counter = self.counter + 1


class Helper:
    """The collaborator of the sample: the type the sample calls into and
    whose state it reads.

    It stands in the file of the sample, so that both sides of the pair hold
    the same two types in one file.
    """

    def __init__(self):
        self.total = 0

    def add(self, amount):
        self.total = self.total + amount
        return self.total
