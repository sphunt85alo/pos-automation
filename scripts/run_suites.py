#!/usr/bin/env python3
"""Isolated test/report execution. Always generate Allure; never hide a test failure."""
import argparse
from datetime import datetime, timezone
import json
import html
from pathlib import Path
import shutil
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[1]


def run(args, execute=subprocess.run):
    run_id = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ-') + uuid.uuid4().hex[:8]
    directory = Path(args.output).resolve() / run_id
    directory.mkdir(parents=True, exist_ok=False)
    results = directory / 'allure-results'
    report = directory / 'allure-report'
    selection_name = args.unit_tests or args.suites
    # Carry trend data only from the same selection, never old test result files.
    for previous in sorted(directory.parent.glob('*/run.json'), reverse=True):
        try:
            data = json.loads(previous.read_text())
        except (OSError, ValueError):
            continue
        if not isinstance(data, dict):
            continue
        history = previous.parent / 'allure-report/history'
        if data.get('selection') == selection_name and data.get('allureExitCode') == 0 and history.is_dir():
            shutil.copytree(history, results / 'history')
            break
    common = [args.mvn, *args.maven_arg,
              '-Dreport.email.enabled=false',
              '-Dreport.output.directory=' + str(directory / 'summary'),
              '-Dallure.results.directory=' + str(results),
              '-Dallure.report.directory=' + str(report)]
    if args.unit_tests:
        tests = ['test', '-Dtest=' + args.unit_tests]
    else:
        tests = ['test-compile', 'failsafe:integration-test', 'failsafe:verify', '-Dit.test=' + args.suites]
    if args.config:
        common.append('-Dconfig.file=' + str(Path(args.config).resolve()))
    manifest = {'runId': run_id, 'selection': selection_name,
                'resultsDirectory': str(results), 'allureReportDirectory': str(report)}
    print('Run artifacts:', directory, flush=True)
    for phase, goals in [('tests', tests), ('allure', ['allure:report'])]:
        try:
            with (directory / (phase + '.log')).open('w') as log:
                outcome = execute(common + goals, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
            manifest[phase + 'ExitCode'] = outcome.returncode
        except OSError as error:
            manifest[phase + 'ExitCode'] = 127
            # Do not include arbitrary subprocess arguments or credentials in diagnostics.
            manifest[phase + 'Error'] = type(error).__name__
        (directory / 'run.json').write_text(json.dumps(manifest, indent=2) + '\n')
    summaries = sorted(str(p.relative_to(directory)) for p in directory.glob('summary/*/report.html'))
    manifest['summaries'] = summaries
    for summary in summaries:
        path = directory / summary
        content = path.read_text()
        content = content.replace('</body>', '<p><a href="../../allure-report/index.html">Open detailed Allure report</a>'
                                  ' (serve this run folder over HTTP)</p></body>')
        path.write_text(content)
    links = ''.join('<li><a href="' + html.escape(value, quote=True) + '">Suite summary</a></li>' for value in summaries)
    (directory / 'index.html').write_text('<!doctype html><meta charset="utf-8"><title>POS run reports</title>'
                                         '<h1>POS run reports</h1><p>Selection: ' + html.escape(selection_name) + '</p><ul>'
                                         + links + '<li><a href="allure-report/index.html">Detailed Allure report</a></li></ul>'
                                         '<p>Serve this folder over HTTP to view Allure.</p>')
    manifest['summaryStatus'] = 'READY' if summaries else 'MISSING'
    manifest['status'] = 'PASS' if summaries and manifest['testsExitCode'] == manifest['allureExitCode'] == 0 else 'FAIL'
    (directory / 'run.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print('Tests exit code:', manifest['testsExitCode'], '| Allure exit code:', manifest['allureExitCode'])
    for summary in summaries:
        print('Summary:', directory / summary)
    print('Allure:', report)
    # Each run retains its own Allure history. No previous test results are copied in.
    return manifest['testsExitCode'] or manifest['allureExitCode'] or (0 if summaries else 2)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    fallback = '/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn'
    parser.add_argument('--mvn', default=shutil.which('mvn') or fallback)
    selection = parser.add_mutually_exclusive_group()
    selection.add_argument('--suites', default='SanitySuite', help='Failsafe selection; comma-separated suites or Suite#method')
    selection.add_argument('--unit-tests', help='Device-free Surefire selection, useful for report fixtures')
    parser.add_argument('--output', default=str(ROOT / 'results/run-reports'))
    parser.add_argument('--config', help='Optional config.properties override')
    parser.add_argument('--maven-arg', action='append', default=[], help='For example --maven-arg=-o')
    raise SystemExit(run(parser.parse_args()))


if __name__ == '__main__':
    main()
