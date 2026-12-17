"""Portable local lifecycle. Only the retailflow project and its named function are modified."""
from pathlib import Path
import base64
import json
import os
import re
import secrets
import subprocess
import sys
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
FUNCTION = 'nuclio-nuclio-retailflow-csv'


def run(*args, capture=False, check=True, timeout=1800):
    result = subprocess.run(list(args), cwd=ROOT, text=True, capture_output=capture, check=check, timeout=timeout)
    return result.stdout.strip() if capture else result.returncode


def compose(*args, **kwargs):
    return run('docker', 'compose', '--project-name', 'retailflow', '--project-directory', str(ROOT), *args, **kwargs)


def http(url, method='GET', body=None, headers=None, timeout=15):
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data=data, method=method, headers={'Content-Type': 'application/json', **(headers or {})})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        raw = response.read()
        return json.loads(raw) if raw and 'json' in response.headers.get('Content-Type', '') else raw


def wait_http(url, seconds=240):
    deadline = time.monotonic() + seconds
    last = ''
    while time.monotonic() < deadline:
        try:
            return http(url, timeout=3)
        except (OSError, ValueError) as error:
            last = str(error)
        time.sleep(2)
    raise RuntimeError(f'Timed out waiting for {url}: {last}')


def resolve_nuclio():
    # Use exact registry metadata, not an assumed version/architecture suffix.
    url = 'https://quay.io/api/v1/repository/nuclio/dashboard/tag/?onlyActiveTags=true&limit=100&filter_tag_name=like:1.16.9'
    page = http(url)
    tags = [t for t in page.get('tags', []) if re.fullmatch(r'(?:v)?1\.16\.9(?:-amd64)?', t['name'])]
    tags.sort(key=lambda t: not t['name'].endswith('-amd64'))
    if not tags:
        raise RuntimeError('Quay did not return an exact Nuclio 1.16.9 dashboard tag. Supply a verified 1.16.9 digest in .env; do not use latest.')
    tag = tags[0]
    digest = tag['manifest_digest']
    if not re.fullmatch(r'sha256:[a-f0-9]{64}', digest):
        raise RuntimeError('Invalid Nuclio registry digest')
    return f'quay.io/nuclio/dashboard:{tag["name"]}@{digest}'


def java_tool(name):
    home = os.environ.get('JAVA_HOME')
    return str(Path(home)/'bin'/(name+('.exe' if os.name=='nt' else ''))) if home else name


def prepare_keys(directory, password):
    version = subprocess.run([java_tool('java'),'--version'],cwd=ROOT,capture_output=True,text=True,check=True,timeout=10).stdout
    if not re.match(r'(?:java|openjdk) 21(?:[ .]|$)',version):
        raise RuntimeError('Select Java 21 in JAVA_HOME/PATH for this process; no global changes are needed.')
    store, public = directory/'signing.p12', directory/'public.pem'
    legacy = directory/'private.pem'
    environment = {**os.environ, 'RETAILFLOW_KEYSTORE_PASSWORD':password}
    if not store.exists():
        if legacy.exists() and public.exists():
            # Preserve an existing locally generated key while encrypting it at rest.
            certificate = subprocess.run(['openssl','req','-new','-x509','-key',str(legacy),'-subj','/CN=RetailFlowLocal','-days','3650'],cwd=ROOT,capture_output=True,check=True,timeout=30).stdout
            subprocess.run(['openssl','pkcs12','-export','-name','retailflow','-inkey',str(legacy),'-out',str(store),'-passout','env:RETAILFLOW_KEYSTORE_PASSWORD'],input=certificate,env=environment,cwd=ROOT,capture_output=True,check=True,timeout=30)
            legacy.unlink()  # Exact generated file only; the cryptographic key is preserved in PKCS12.
        elif legacy.exists() or public.exists():
            raise RuntimeError('Incomplete RSA material. Restore the matching pair; setup will not overwrite keys.')
        else:
            subprocess.run([java_tool('keytool'),'-genkeypair','-alias','retailflow','-keyalg','RSA','-keysize','3072','-sigalg','SHA256withRSA',
                            '-validity','3650','-dname','CN=RetailFlowLocal','-storetype','PKCS12','-keystore',str(store),
                            '-storepass:env','RETAILFLOW_KEYSTORE_PASSWORD','-noprompt'],env=environment,cwd=ROOT,capture_output=True,check=True,timeout=60)
    if not public.exists():
        certificate=subprocess.run([java_tool('keytool'),'-exportcert','-rfc','-alias','retailflow','-keystore',str(store),
                                    '-storepass:env','RETAILFLOW_KEYSTORE_PASSWORD'],env=environment,cwd=ROOT,capture_output=True,check=True,timeout=30).stdout
        public_bytes=subprocess.run(['openssl','x509','-pubkey','-noout'],input=certificate,cwd=ROOT,capture_output=True,check=True,timeout=30).stdout
        public.write_bytes(public_bytes)
    if os.name!='nt':store.chmod(0o644)  # Parent 0700 protects host access; direct Auth bind is readable by its UID.


def setup():
    env_file = ROOT / '.env'
    if not env_file.exists():
        values = {name: secrets.token_hex(24) for name in ['POSTGRES_PASSWORD', 'AUTH_DB_PASSWORD', 'TASK_DB_PASSWORD', 'NOTIFICATION_DB_PASSWORD', 'ACTIVITY_DB_PASSWORD', 'RABBIT_PASSWORD']}
        values['RABBIT_USER'] = 'retailflow_app'
        values['NUCLIO_DASHBOARD_IMAGE'] = 'RESOLVED_BY_SETUP'
        env_file.write_text(''.join(f'{k}={v}\n' for k, v in values.items()), encoding='utf-8', newline='\n')
        if os.name != 'nt': env_file.chmod(0o600)
    text = env_file.read_text(encoding='utf-8')
    values = dict(line.split('=',1) for line in text.splitlines() if '=' in line and not line.startswith('#'))
    if 'JWT_KEYSTORE_PASSWORD' not in values:
        values['JWT_KEYSTORE_PASSWORD'] = secrets.token_hex(24)
        env_file.write_text(text+'JWT_KEYSTORE_PASSWORD='+values['JWT_KEYSTORE_PASSWORD']+'\n',encoding='utf-8',newline='\n')
    directory = ROOT / 'secrets'
    directory.mkdir(exist_ok=True)
    if os.name != 'nt': directory.chmod(0o700)
    prepare_keys(directory, values['JWT_KEYSTORE_PASSWORD'])
    text = env_file.read_text(encoding='utf-8')
    if 'NUCLIO_DASHBOARD_IMAGE=RESOLVED_BY_SETUP' in text:
        image = resolve_nuclio()
        env_file.write_text(text.replace('NUCLIO_DASHBOARD_IMAGE=RESOLVED_BY_SETUP', 'NUCLIO_DASHBOARD_IMAGE='+image), encoding='utf-8', newline='\n')
    print('Local .env and RSA pair are ready. Existing values and keys were preserved.')


def function_config():
    data = json.loads((ROOT/'functions/csv/function.json').read_text(encoding='utf-8'))
    data['spec']['build']['functionSourceCode'] = base64.b64encode((ROOT/'functions/csv/handler.py').read_bytes()).decode()
    return data


def deploy_function():
    # Dashboard's image healthcheck uses its separate internal 8082 readiness server.
    # The public 8070 listener serves the dashboard root; /api/healthz does not exist.
    wait_http('http://localhost:8070/', seconds=180)
    desired = function_config()
    headers = {'x-nuclio-project-name': 'retailflow', 'x-nuclio-project-namespace': 'nuclio', 'x-nuclio-function-namespace': 'nuclio', 'x-nuclio-wait-function-action': 'false'}
    # Project create is idempotent: only a conflict is ignored.
    try:
        http('http://localhost:8070/api/projects', 'POST', {'metadata': {'name': 'retailflow', 'namespace': 'nuclio'}, 'spec': {}}, headers, timeout=30)
    except urllib.error.HTTPError as error:
        if error.code != 409: raise
    current = http('http://localhost:8070/api/functions', headers=headers)
    existing = current.get('retailflow-csv')
    if existing and existing.get('status', {}).get('state') == 'ready' and existing.get('spec', {}).get('build', {}).get('functionSourceCode') == desired['spec']['build']['functionSourceCode'] and existing.get('spec', {}).get('triggers', {}).get('http', {}).get('attributes', {}).get('disablePortPublishing') is True:
        run('docker', 'start', FUNCTION, capture=True)
    else:
        endpoint = 'http://localhost:8070/api/functions' + ('/retailflow-csv' if existing else '')
        try:
            http(endpoint, 'PUT' if existing else 'POST', desired, headers, timeout=600)
        except urllib.error.HTTPError as error:
            if error.code != 504: raise
            # The dashboard can time out while its accepted build continues.
            # Inspect state/source below; do not submit the mutation again.
            print('Nuclio response timed out; checking deployment state.')
    deadline = time.monotonic()+300
    while time.monotonic() < deadline:
        result = http('http://localhost:8070/api/functions', headers=headers)
        function = result.get('retailflow-csv', {})
        state = function.get('status', {}).get('state')
        matching = function.get('spec', {}).get('build', {}).get('functionSourceCode') == desired['spec']['build']['functionSourceCode']
        if state == 'ready' and matching: break
        if state in ['error', 'unhealthy'] and matching: raise RuntimeError('Nuclio function deployment failed; inspect localhost:8070 function logs.')
        time.sleep(3)
    else: raise RuntimeError('Nuclio readiness timeout')
    details = json.loads(run('docker', 'inspect', FUNCTION, capture=True))[0]
    if 'retailflow' not in details['NetworkSettings']['Networks']:
        raise RuntimeError('Nuclio function did not attach to the retailflow network')
    ports = details['NetworkSettings'].get('Ports', {})
    bindings = [b for values in ports.values() if values for b in values]
    if bindings:
        run('docker', 'stop', FUNCTION, capture=True)
        raise RuntimeError('Function stopped: an HTTP host port was published despite disablePortPublishing; inspect the Nuclio trigger configuration.')
    # Direct invocation via Docker DNS, on the same network as Task. No ephemeral container IP.
    compose('run', '--rm', '--no-deps', '-T', '--entrypoint', 'wget', 'task-service-1', '-qO-', '--header=Content-Type:application/json', '--post-data={"tasks":[]}', 'http://'+FUNCTION+':8080')
    print('Nuclio CSV function is ready; network and published bindings checked.')


def start():
    setup()
    run('docker', 'info', capture=True, timeout=30)
    missing = [app for app in ['shell','tasks-mfe','activity-mfe'] if not (ROOT/'frontend'/app/'package-lock.json').exists()]
    if missing:
        raise RuntimeError('Missing frontend lockfiles. Run python scripts/prepare-frontends.py, review the generated files, then retry start.')
    compose('config', '--quiet')
    for service in ['auth-service','task-service-1','notification-service','activity-service','shell','tasks-mfe','activity-mfe']:
        compose('build', service)  # Sequential builds avoid excess RAM use.
    compose('up', '-d', 'nuclio')
    deploy_function()  # Build FaaS before starting all five JVMs.
    compose('up', '-d', '--wait', '--wait-timeout', '360')
    wait_http('http://localhost:8080/health')
    print('RetailFlow: http://localhost:8080 | RabbitMQ: http://localhost:15672 | Nuclio: http://localhost:8070')


def stop():
    run('docker', 'info', capture=True, timeout=30)
    # Exact function name plus ownership label guard; never enumerate unrelated containers for deletion.
    result = subprocess.run(['docker','inspect',FUNCTION],cwd=ROOT,capture_output=True,text=True)
    if result.returncode == 0:
        item = json.loads(result.stdout)[0]
        if item['Config'].get('Labels', {}).get('app') != 'retailflow':
            raise RuntimeError('Refusing to stop a function without the expected RetailFlow ownership label')
        run('docker','stop',FUNCTION, capture=True)
    compose('stop','--timeout','30')
    print('RetailFlow stopped. All database/broker volumes and function configuration are preserved.')


def main():
    actions={'setup':setup,'start':start,'stop':stop,'deploy-function':deploy_function}
    if len(sys.argv)!=2 or sys.argv[1] not in actions: raise SystemExit('Usage: python scripts/retailflow.py setup|start|stop|deploy-function')
    try: actions[sys.argv[1]]()
    except Exception as error:
        # Do not print command objects containing secrets or login responses.
        print(f'RetailFlow {sys.argv[1]} failed: {type(error).__name__}: {error}',file=sys.stderr)
        raise SystemExit(1)


if __name__ == '__main__': main()
