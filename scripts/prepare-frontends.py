"""Resolve real npm lockfiles once; subsequent builds and verification use npm ci."""
from pathlib import Path
import os
import json
import subprocess

root=Path(__file__).resolve().parents[1]
npm='npm.cmd' if os.name=='nt' else 'npm'
for app in ['shell','tasks-mfe','activity-mfe','e2e']:
    folder=root/'frontend'/app
    manifest=json.loads((folder/'package.json').read_text(encoding='utf-8'))
    lock=folder/'package-lock.json'
    locked=json.loads(lock.read_text(encoding='utf-8')).get('packages',{}).get('',{}) if lock.exists() else {}
    if any(locked.get(key,{})!=manifest.get(key,{}) for key in ['dependencies','devDependencies']):
        subprocess.run([npm,'install','--package-lock-only','--ignore-scripts','--fetch-retries=0','--fetch-timeout=15000'],cwd=folder,check=True,timeout=180)
print('All frontend lockfiles exist. Review and commit them before publication.')
