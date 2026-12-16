class _TokenType(tuple):
    def __getattr__(self, name):
        return _TokenType()


Token = _TokenType()
Text = Token.Text
