#!/usr/bin/env python3
"""Diagnose WDA reuse across serial sessions; never reinstall as an automatic retry."""
import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
import fcntl
import json
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import time
from urllib.error import URLError
from urllib.request import urlopen
import uuid

ROOT = Path(__file__).resolve().parents[1]
NODE_BIN = Path.home() / 'Library/Caches/JetBrains/IntelliJIdea2026.2/acp-agents/.runtimes/node/24.19.0/bin'


def stop_process(process):
    if process.poll() is not None:
        return
    os.killpg(process.pid, signal.SIGTERM)
    try:
        process.wait(timeout=10)
    except subprocess.TimeoutExpired:
        os.killpg(process.pid, signal.SIGKILL)
        process.wait()


def status(url):
    try:
        with urlopen(url.rstrip('/') + '/status', timeout=2) as response:
            return json.load(response)
    except (OSError, ValueError, URLError) as error:
        return {'unavailable': type(error).__name__}


def snapshot(path, server_url, wda_url):
    # Capture process ownership without command arguments or credentials.
    processes = subprocess.run(['ps', '-axo', 'pid,ppid,comm'], capture_output=True, text=True)
    path.write_text(json.dumps(dict(
        at=datetime.now(timezone.utc).isoformat(),
        appium=status(server_url) if server_url else None,
        wda=status(wda_url),
        processes=[line for line in processes.stdout.splitlines()
                   if any(name in line.lower() for name in ('xcodebuild', 'node', 'iproxy'))],
    ), indent=2) + '\n')


@contextmanager
def appium_server(args, mode, output):
    if mode == 'managed':
        yield None
        return
    if mode == 'external':
        if status(args.server_url).get('value', {}).get('ready') is not True:
            raise RuntimeError('External Appium is not ready')
        yield args.server_url
        return
    env = os.environ.copy()
    env['PATH'] = str(NODE_BIN) + os.pathsep + env.get('PATH', '')
    executable = args.appium or shutil.which('appium', path=env['PATH'])
    if not executable:
        raise RuntimeError('Appium executable not found; supply --appium /path/to/appium')
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    url = f'http://127.0.0.1:{port}'
    with (output / 'appium.log').open('w') as stream:
        process = subprocess.Popen([executable, '--address', '127.0.0.1', '--port', str(port)],
                                   stdout=stream, stderr=subprocess.STDOUT, env=env,
                                   start_new_session=True)
        try:
            deadline = time.monotonic() + 30
            while status(url).get('value', {}).get('ready') is not True:
                if process.poll() is not None or time.monotonic() >= deadline:
                    raise RuntimeError('Persistent Appium failed to start; inspect appium.log')
                time.sleep(0.5)
            yield url
        finally:
            stop_process(process)


def run_mode(args, mode, output):
    output.mkdir()
    results = []
    with appium_server(args, mode, output) as server_url:
        # useNewWDA=true can stop its own runner at teardown. Establish a normal
        # baseline session afterward before requiring cached-instance reuse.
        phases = [] if args.reuse_only else [('fresh-start', 'WdaSessionCheck', True)]
        phases += [('existing-start', 'WdaSessionCheck', False),
                   ('reuse-1', 'WdaSessionCheck', False), ('reuse-2', 'WdaSessionCheck', False)]
        if args.with_customer_checks:
            phases += [('combination-1-first', 'CustomerSuite#addCustomerWithRequiredFields', False),
                       ('combination-1-repeat', 'CustomerSuite#addCustomerWithRequiredFields', False)]
        if args.with_sanity_checks:
            phases += [('sanity-first', 'SanitySuite', False), ('sanity-repeat', 'SanitySuite', False)]
        for name, test, fresh in phases:
            command = [args.mvn, '-o', 'test-compile', 'failsafe:integration-test', 'failsafe:verify',
                       '-Dit.test=' + test, '-Dwda.useNewWDA=' + str(fresh).lower(),
                       '-Dwda.showXcodeLog=true', '-Dreport.email.enabled=false',
                       '-Dwda.restartOnAuthorizationFailure=' + str(args.recover_authorization).lower(),
                       '-Dappium.server.managed=' + str(server_url is None).lower()]
            if server_url:
                command.append('-Dappium.server.url=' + server_url)
            if args.config_file:
                command.append('-Dconfig.file=' + str(args.config_file.resolve()))
            log = output / (name + '.log')
            print(f'Starting {mode}/{name}', flush=True)
            snapshot(output / (name + '-before.json'), server_url, args.wda_status_url)
            server_log = output / 'appium.log' if mode == 'persistent' else getattr(args, 'server_log', None)
            server_log_offset = server_log.stat().st_size if server_log else 0
            with log.open('w') as stream:
                process = subprocess.Popen(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT,
                                           start_new_session=True)
                try:
                    code = process.wait(timeout=300)
                except subprocess.TimeoutExpired:
                    stop_process(process)
                    code = 124
                except KeyboardInterrupt:
                    stop_process(process)
                    raise
            snapshot(output / (name + '-after.json'), server_url, args.wda_status_url)
            content = log.read_text(errors='replace')
            if server_log:
                with server_log.open('rb') as stream:
                    stream.seek(server_log_offset)
                    server_content = stream.read().decode(errors='replace')
                (output / (name + '-server.log')).write_text(server_content)
                content += '\n' + server_content
            reused = 'Will reuse previously cached WDA instance' in content
            recovered = 'restarting the installed WDA runner once' in content
            needs_reuse = name.startswith('reuse-') or name in ('sanity-repeat', 'combination-1-repeat')
            health_verified = 'WDA UI hierarchy and screenshot access verified' in content
            passed = code == 0 and health_verified and (not needs_reuse or (reused and not recovered))
            result = dict(phase=name, exit_code=code, passed=passed, reuse_observed=reused,
                          runner_restart_attempted=recovered,
                          ui_access_verified=health_verified,
                          authorization_error='Code=41' in content or 'Not authorized for performing UI testing actions' in content,
                          pairing_error='InvalidHostID' in content, log=str(log))
            results.append(result)
            (output / 'results.json').write_text(json.dumps(results, indent=2) + '\n')
            print(f'{mode}/{name}: ' + ('PASSED' if passed else 'FAILED'), flush=True)
            if not passed:
                print(f'Stopped this mode. Inspect {log}; no automatic reinstall retry was performed.', flush=True)
                return False
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mvn', default=shutil.which('mvn'), help='Maven executable path')
    parser.add_argument('--config-file', type=Path)
    parser.add_argument('--reuse-only', action='store_true', help='Use installed WDA without uninstalling')
    parser.add_argument('--server-mode', choices=['managed', 'persistent', 'external', 'compare'], default='managed',
                        help='compare runs managed then persistent, even if the first mode fails')
    parser.add_argument('--server-url', default='http://127.0.0.1:4723', help='Existing external Appium URL')
    parser.add_argument('--server-log', type=Path, help='Readable Appium log required for external reuse evidence')
    parser.add_argument('--appium', help='Appium executable for persistent/compare mode')
    parser.add_argument('--wda-status-url', default='http://127.0.0.1:8100', help='Optional diagnostic WDA endpoint')
    parser.add_argument('--with-customer-checks', action='store_true', help='Create two test customers after reuse checks')
    parser.add_argument('--with-sanity-checks', action='store_true', help='Run two cash sales after reuse checks')
    parser.add_argument('--recover-authorization', action='store_true',
                        help='Permit one installed-runner restart on Code 41; later reuse checks must not need it')
    args = parser.parse_args()
    if not args.mvn:
        parser.error('Maven is not on PATH; supply --mvn /path/to/mvn')
    if args.server_mode == 'external' and (not args.server_log or not args.server_log.is_file()):
        parser.error('--server-mode external requires --server-log /path/to/appium.log')
    target = ROOT / 'target'
    target.mkdir(exist_ok=True)
    with (target / 'wda-recovery.lock').open('a') as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            parser.error('Another WDA recovery command is already running')
        stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ') + '-' + uuid.uuid4().hex[:6]
        output = target / 'wda-recovery' / stamp
        output.mkdir(parents=True)
        print(f'Logs: {output}', flush=True)
        print('Keep the iPad unlocked with Enable UI Automation ON; stop competing automation.', flush=True)
        modes = ['managed', 'persistent'] if args.server_mode == 'compare' else [args.server_mode]
        summary = {}
        for mode in modes:
            try:
                summary[mode] = run_mode(args, mode, output / mode)
            except (RuntimeError, OSError) as error:
                print(f'{mode}: {error}', flush=True)
                summary[mode] = False
            (output / 'summary.json').write_text(json.dumps(summary, indent=2) + '\n')
        return 0 if all(summary.values()) else 1


if __name__ == '__main__':
    sys.exit(main())
