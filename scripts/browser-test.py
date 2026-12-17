"""Run serial production-browser acceptance with a project-local Playwright browser cache."""
from pathlib import Path
import os
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
folder = root/'frontend/e2e'
environment = {**os.environ, 'PLAYWRIGHT_BROWSERS_PATH': str(root/'.local/browsers')}
npm = 'npm.cmd' if os.name == 'nt' else 'npm'
runner = folder/'node_modules/.bin'/('playwright.cmd' if os.name == 'nt' else 'playwright')
subprocess.run([npm, 'ci'], cwd=folder, env=environment, check=True, timeout=180)
if not environment.get('RETAILFLOW_BROWSER_CHANNEL'):
    subprocess.run([str(runner), 'install', 'chromium'], cwd=folder, env=environment, check=True, timeout=300)
subprocess.run([npm, 'test', '--', *sys.argv[1:]], cwd=folder, env=environment, check=True, timeout=600)
