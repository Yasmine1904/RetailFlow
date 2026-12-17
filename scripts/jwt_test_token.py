"""Local acceptance fixture. Never logs signed tokens or private key bytes."""
import base64
import json
import os
import subprocess
import time
from retailflow import ROOT, java_tool


def b64(value): return base64.urlsafe_b64encode(value).rstrip(b'=')


def signed_token(expired=False, issuer='retailflow-auth', audience='retailflow', lifetime=3600):
    now=int(time.time())
    claims={'sub':'00000000-0000-0000-0000-000000000001','username':'alex','role':'MANAGER','iss':issuer,'aud':[audience],'iat':now-7200,'exp':now-3600 if expired else now+lifetime}
    if audience is None:claims.pop('aud')
    payload=b'.'.join(b64(json.dumps(part,separators=(',',':')).encode()) for part in [{'alg':'RS256','typ':'JWT'},claims])
    values=dict(line.split('=',1) for line in (ROOT/'.env').read_text(encoding='utf-8').splitlines() if '=' in line and not line.startswith('#'))
    environment={**os.environ,'RETAILFLOW_KEYSTORE_PASSWORD':values['JWT_KEYSTORE_PASSWORD']}
    result=subprocess.run([java_tool('java'),str(ROOT/'scripts/SignTestToken.java'),str(ROOT/'secrets/signing.p12')],input=payload,capture_output=True,env=environment,check=True,cwd=ROOT,timeout=20)
    return (payload+b'.'+result.stdout.strip()).decode()
