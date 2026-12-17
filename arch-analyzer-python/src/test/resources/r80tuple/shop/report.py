class Report:
    "A report of the shop."

    def __init__(self, name):
        self.name = name

    def summary(self):
        return self.count


def build():
    "Builds the reports of the shop."
    queue = [(Report("first"), 1)]
    while queue:
        report, count = queue.pop()
        report.count = count
