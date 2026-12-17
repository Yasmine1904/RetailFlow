$ErrorActionPreference = 'Stop'
python (Join-Path $PSScriptRoot 'retailflow.py') 'setup'
exit $LASTEXITCODE
