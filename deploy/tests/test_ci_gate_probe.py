"""Temporary negative check for task #136; removed after observing CI failure."""
import unittest

class GateProbe(unittest.TestCase):
    def test_intentional_failure(self):
        self.fail('Intentional CI gate check: release artifact and deployment must be skipped')
