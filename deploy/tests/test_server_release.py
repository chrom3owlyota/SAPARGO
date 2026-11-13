"""Exercise deployment failure paths without touching Docker or the real server."""
import hashlib
import io
import json
import os
import subprocess
import tarfile
import tempfile
import unittest
import zipfile
from pathlib import Path

DEPLOY = Path(__file__).resolve().parents[1]
SHA = "1" * 40
OLD_IMAGE = "sapargo:previous"

DOCKER = r'''#!/usr/bin/env python3
import json, os, sys
from pathlib import Path
root = Path(os.environ['FAKE_ROOT'])
state_path = root / 'state.json'
state = json.loads(state_path.read_text())
args = sys.argv[1:]
with (root / 'calls').open('a') as log:
    log.write('docker ' + ' '.join(args) + '\n')
if args[0] == 'compose':
    args = args[5:]
    if args[:3] == ['ps', '-q', 'app']:
        print('app-id')
    elif args[0] == 'up':
        image = next(line.split('=', 1)[1] for line in (root / 'app/.env').read_text().splitlines() if line.startswith('SAPARGO_IMAGE='))
        state['image'] = image
        state_path.write_text(json.dumps(state))
        if image != 'sapargo:previous' and os.environ.get('FAIL_START'):
            sys.exit(1)
        if image == 'sapargo:previous' and os.environ.get('FAIL_ROLLBACK'):
            sys.exit(1)
    elif 'pg_dump' in args:
        sys.stdout.buffer.write(b'fake database dump')
    elif 'pg_restore' in args:
        sys.stdin.buffer.read()
        print('database contents')
    else:
        raise RuntimeError(args)
elif args[0] == 'inspect':
    print(state['image'] if '.Config.Image' in args[2] else 'healthy')
elif args[0] == 'exec':
    print(os.environ['JAR_HASH'] + '  /app/app.jar')
elif args[0] == 'build':
    pass
elif args[:2] == ['image', 'ls']:
    print(state['image'])
    print('sapargo:previous')
elif args[:2] == ['image', 'inspect']:
    pass
else:
    raise RuntimeError(args)
'''

CURL = r'''#!/usr/bin/env python3
import json, os, sys
from pathlib import Path
state = json.loads((Path(os.environ['FAKE_ROOT']) / 'state.json').read_text())
if os.environ.get('FAIL_HTTP') and state['image'] != 'sapargo:previous':
    print('503')
    sys.exit(22)
print('401' if sys.argv[-1].endswith('/api/admin/users') else '200')
'''


class ServerReleaseTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for name in ('app', 'bin', 'backups'):
            (self.root / name).mkdir()
        for name in ('compose.yaml', 'compose.server.yaml'):
            (self.root / 'app' / name).touch()
        (self.root / 'app/.env').write_text(f'SAPARGO_IMAGE={OLD_IMAGE}\nKEEP_ME=value\n')
        (self.root / 'state.json').write_text(json.dumps({'image': OLD_IMAGE}))
        for name, content in [('sudo', '#!/bin/sh\n[ "$1" = -n ] && shift\nexec "$@"\n'), ('docker', DOCKER), ('curl', CURL)]:
            path = self.root / 'bin' / name
            path.write_text(content)
            path.chmod(0o755)
        jar = io.BytesIO()
        with zipfile.ZipFile(jar, 'w') as archive:
            archive.writestr('BOOT-INF/classes/kg/attractor/sapargo/SapargoApplication.class', 'test')
            archive.writestr('BOOT-INF/classes/static/index.html', 'test')
        self.jar_hash = hashlib.sha256(jar.getvalue()).hexdigest()
        bundle = io.BytesIO()
        with tarfile.open(fileobj=bundle, mode='w') as archive:
            for name, value in [('app.jar', jar.getvalue()), ('app.jar.sha256', (self.jar_hash + '  app.jar\n').encode())]:
                info = tarfile.TarInfo(name)
                info.size = len(value)
                archive.addfile(info, io.BytesIO(value))
        self.bundle = bundle.getvalue()
        self.env = dict(os.environ, HOME=str(self.root), PATH=str(self.root / 'bin') + ':' + os.environ['PATH'],
                        FAKE_ROOT=str(self.root), JAR_HASH=self.jar_hash,
                        SAPARGO_APP_DIR=str(self.root / 'app'), SAPARGO_BACKUP_DIR=str(self.root / 'backups'),
                        SAPARGO_DEPLOY_FILES=str(DEPLOY), SAPARGO_SITE_URL='https://example.test')

    def run_release(self, *args, **env):
        return subprocess.run(['bash', str(DEPLOY / 'server-release.sh'), *args], input=self.bundle,
                              env=dict(self.env, **env), capture_output=True, timeout=15)

    def test_success_preserves_config_and_creates_backup(self):
        result = self.run_release('deploy', SHA)
        self.assertEqual(0, result.returncode, result.stderr.decode())
        self.assertIn('DEPLOY_OK', result.stdout.decode())
        self.assertEqual(f'SAPARGO_IMAGE=sapargo:{SHA}\nKEEP_ME=value\n', (self.root / 'app/.env').read_text())
        backup = Path((self.root / 'app/.last-release-backup').read_text().strip())
        self.assertTrue((backup / 'database.dump').is_file())
        self.assertIn(OLD_IMAGE, (backup / 'env.before').read_text())
        calls = (self.root / 'calls').read_text()
        self.assertNotIn(' down', calls)
        self.assertNotIn('volume rm', calls)
        self.assertIn('--no-deps --no-build', calls)

    def test_failed_start_or_http_check_rolls_back_and_fails_the_job(self):
        for failure in ('FAIL_START', 'FAIL_HTTP'):
            with self.subTest(failure=failure):
                result = self.run_release('deploy', SHA, **{failure: '1'})
                self.assertNotEqual(0, result.returncode)
                self.assertIn('ROLLBACK_OK', result.stdout.decode(), result.stderr.decode())
                self.assertIn(OLD_IMAGE, (self.root / 'app/.env').read_text())
                backup = Path((self.root / 'app/.last-release-backup').read_text().strip())
                self.assertIn(OLD_IMAGE, (backup / 'env.before').read_text())

    def test_failed_rollback_is_reported_explicitly(self):
        result = self.run_release('deploy', SHA, FAIL_START='1', FAIL_ROLLBACK='1')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('ROLLBACK_FAILED', result.stderr.decode())

    def test_manual_rollback_uses_the_saved_previous_version(self):
        result = self.run_release('deploy', SHA)
        self.assertEqual(0, result.returncode, result.stderr.decode())
        result = self.run_release('rollback')
        self.assertEqual(0, result.returncode, result.stderr.decode())
        self.assertIn(OLD_IMAGE, (self.root / 'app/.env').read_text())

    def test_ci_key_rejects_arbitrary_shell_commands_before_accessing_server(self):
        for command in ('whoami', 'deploy x; touch /tmp/unwanted', 'rollback'):
            result = self.run_release('--ssh', SSH_ORIGINAL_COMMAND=command)
            self.assertNotEqual(0, result.returncode)
            self.assertIn('Only check and deploy', result.stderr.decode())
            self.assertFalse((self.root / 'calls').exists())


if __name__ == '__main__':
    unittest.main()
