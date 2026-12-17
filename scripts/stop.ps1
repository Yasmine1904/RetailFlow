$ErrorActionPreference = 'Stop'
python (Join-Path $PSScriptRoot 'retailflow.py') 'stop'
exit $LASTEXITCODE
