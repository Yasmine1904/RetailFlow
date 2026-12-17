"""Sequential frontend acceptance, from any current directory."""
from pathlib import Path
import os
import subprocess

root=Path(__file__).resolve().parents[1]
npm='npm.cmd' if os.name=='nt' else 'npm'
for app in ['shell','tasks-mfe','activity-mfe']:
    folder=root/'frontend'/app
    for args in [['ci'],['run','typecheck'],['run','test'],['run','build']]:
        subprocess.run([npm,*args],cwd=folder,check=True,timeout=300)
