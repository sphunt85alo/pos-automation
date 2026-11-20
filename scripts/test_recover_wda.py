"""Device-free checks for the recovery workflow's validation gates."""
import contextlib
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

import recover_wda


class RecoveryWorkflowTest(unittest.TestCase):
    def run_workflow(self, logs, mode='managed', reuse_only=True):
        args = SimpleNamespace(mvn='mvn', reuse_only=reuse_only, with_customer_checks=False,
                               with_sanity_checks=True, config_file=None,
                               wda_status_url='http://127.0.0.1:8100', recover_authorization=False)
        commands = []

        def launch(command, **kwargs):
            commands.append(command)
            content = logs[len(commands) - 1]
            if mode == 'persistent':
                with server_log.open('a') as stream:
                    stream.write(content)
                kwargs['stdout'].write('WDA UI hierarchy and screenshot access verified\n')
            else:
                kwargs['stdout'].write(content)
            return Mock(wait=Mock(return_value=0))

        with TemporaryDirectory() as directory:
            server_log = Path(directory) / mode / 'appium.log'

            @contextlib.contextmanager
            def server(*unused):
                if mode == 'persistent':
                    server_log.write_text('')
                yield 'http://127.0.0.1:4723' if mode == 'persistent' else None

            with patch.object(recover_wda, 'appium_server', side_effect=server), \
                    patch.object(recover_wda, 'snapshot'), \
                    patch.object(recover_wda.subprocess, 'Popen', side_effect=launch):
                passed = recover_wda.run_mode(args, mode, Path(directory) / mode)
            return passed, commands

    def test_sales_require_three_healthy_sessions_and_observed_reuse(self):
        health = 'WDA UI hierarchy and screenshot access verified\n'
        reuse = 'Will reuse previously cached WDA instance\n'
        passed, commands = self.run_workflow([health, health + reuse, health + reuse,
                                              health + reuse, health + reuse])
        self.assertTrue(passed)
        self.assertEqual(len(commands), 5)
        self.assertTrue(all('-Dit.test=WdaSessionCheck' in c for c in commands[:3]))
        self.assertTrue(all('-Dit.test=SanitySuite' in c for c in commands[3:]))
        self.assertTrue(all('-Dwda.useNewWDA=false' in c for c in commands))

    def test_exit_zero_without_reuse_evidence_does_not_run_sales(self):
        health = 'WDA UI hierarchy and screenshot access verified\n'
        passed, commands = self.run_workflow([health, health])
        self.assertFalse(passed)
        self.assertEqual(len(commands), 2)

    def test_persistent_server_reads_reuse_from_each_phase_server_log(self):
        health = 'WDA UI hierarchy and screenshot access verified\n'
        reuse = 'Will reuse previously cached WDA instance\n'
        passed, commands = self.run_workflow([health, reuse, reuse, reuse, reuse], 'persistent')
        self.assertTrue(passed)
        self.assertEqual(len(commands), 5)

    def test_restarted_session_does_not_count_as_healthy_cached_reuse(self):
        health = 'WDA UI hierarchy and screenshot access verified\n'
        passed, commands = self.run_workflow([health, health +
            'Will reuse previously cached WDA instance\nrestarting the installed WDA runner once\n'])
        self.assertFalse(passed)
        self.assertEqual(len(commands), 2)

    def test_fresh_bootstrap_precedes_three_normal_sessions(self):
        health = 'WDA UI hierarchy and screenshot access verified\n'
        reuse = 'Will reuse previously cached WDA instance\n'
        passed, commands = self.run_workflow([health, health, health + reuse, health + reuse,
                                              health + reuse, health + reuse], reuse_only=False)
        self.assertTrue(passed)
        self.assertEqual(len(commands), 6)
        self.assertIn('-Dwda.useNewWDA=true', commands[0])
        self.assertTrue(all('-Dwda.useNewWDA=false' in c for c in commands[1:]))

    def test_exit_zero_without_ui_access_evidence_fails(self):
        passed, commands = self.run_workflow(['WebDriverAgent is ready to accept commands\n'])
        self.assertFalse(passed)
        self.assertEqual(len(commands), 1)


if __name__ == '__main__':
    unittest.main()
