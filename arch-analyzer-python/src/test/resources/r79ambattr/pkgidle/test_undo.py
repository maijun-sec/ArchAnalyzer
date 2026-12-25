# -*- coding: utf-8 -*-
"""The test of the other package that reads the attribute the module writes."""
from pkg.undo import UndoDelegator


class UndoDelegatorTest:
    def setUp(self):
        self.delegator = UndoDelegator()

    def tearDown(self):
        self.delegator.resetcache()

    def test_event(self):
        self.delegator.undo_event('event')
        self.delegator.pointer = 3
