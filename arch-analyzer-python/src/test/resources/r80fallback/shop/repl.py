try:
    from shop.colored import InteractiveConsole as Console
except ModuleNotFoundError:
    from shop.plain import InteractiveConsole as Console


class Repl(Console):
    "The console of the shop."

    def run(self):
        return self.prompt
