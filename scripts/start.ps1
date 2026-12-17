$ErrorActionPreference = 'Stop'
python (Join-Path $PSScriptRoot 'retailflow.py') 'start'
exit $LASTEXITCODE
