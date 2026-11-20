import importlib.util
import json
from pathlib import Path
from types import SimpleNamespace
import tempfile
import unittest

spec = importlib.util.spec_from_file_location('run_suites', Path(__file__).with_name('run_suites.py'))
workflow = importlib.util.module_from_spec(spec)
spec.loader.exec_module(workflow)


class ReportingWorkflowTest(unittest.TestCase):
    def test_history_is_carried_without_copying_previous_test_results(self):
        with tempfile.TemporaryDirectory() as output:
            previous = Path(output) / 'old'
            history = previous / 'allure-report/history'
            history.mkdir(parents=True)
            (history / 'history.json').write_text('{}')
            (previous / 'stale-result.json').write_text('{}')
            (previous / 'run.json').write_text(json.dumps({'selection': 'SanitySuite', 'allureExitCode': 0}))
            def execute(command, **kwargs):
                result_dir = Path(next(v.split('=', 1)[1] for v in command if v.startswith('-Dallure.results.directory=')))
                self.assertTrue((result_dir / 'history/history.json').exists())
                self.assertFalse((result_dir / 'stale-result.json').exists())
                summary = Path(next(v.split('=', 1)[1] for v in command if v.startswith('-Dreport.output.directory='))) / 'fixture/report.html'
                summary.parent.mkdir(parents=True, exist_ok=True)
                summary.write_text('fixture')
                return SimpleNamespace(returncode=0)
            args = SimpleNamespace(output=output, mvn='mvn', maven_arg=[], unit_tests=None,
                                   suites='SanitySuite', config=None)
            self.assertEqual(workflow.run(args, execute), 0)

    def test_failed_tests_still_generate_report_and_preserve_exit_code(self):
        with tempfile.TemporaryDirectory() as output:
            commands = []
            def execute(command, **kwargs):
                commands.append(command)
                return SimpleNamespace(returncode=1 if len(commands) == 1 else 0)
            args = SimpleNamespace(output=output, mvn='mvn', maven_arg=['-o'], unit_tests=None,
                                   suites='SanitySuite', config=None)
            self.assertEqual(workflow.run(args, execute), 1)
            self.assertIn('allure:report', commands[1])
            self.assertIn('-Dreport.email.enabled=false', commands[0])
            paths = [v for v in commands[0] if v.startswith('-Dallure.results.directory=')]
            self.assertEqual(len(paths), 1)
            manifest = json.loads(next(Path(output).glob('*/run.json')).read_text())
            self.assertEqual(manifest['status'], 'FAIL')
            self.assertEqual(manifest['allureExitCode'], 0)

    def test_missing_summary_is_an_error_even_when_maven_reports_success(self):
        with tempfile.TemporaryDirectory() as output:
            args = SimpleNamespace(output=output, mvn='mvn', maven_arg=[], unit_tests='Fixture',
                                   suites=None, config=None)
            self.assertEqual(workflow.run(args, lambda *a, **k: SimpleNamespace(returncode=0)), 2)

    def test_report_failure_is_not_reported_as_a_successful_run(self):
        with tempfile.TemporaryDirectory() as output:
            results = iter([0, 2, 0, 0])
            def execute(command, **kwargs):
                output_arg = next(v for v in command if v.startswith('-Dreport.output.directory='))
                summary = Path(output_arg.split('=', 1)[1]) / 'fixture/report.html'
                summary.parent.mkdir(parents=True, exist_ok=True)
                summary.write_text('fixture')
                return SimpleNamespace(returncode=next(results))
            args = SimpleNamespace(output=output, mvn='mvn', maven_arg=[], unit_tests='MixedResults',
                                   suites=None, config=None)
            self.assertEqual(workflow.run(args, execute), 2)
            self.assertEqual(workflow.run(args, execute), 0)
            self.assertEqual(len(list(Path(output).iterdir())), 2)
