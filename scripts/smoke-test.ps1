$ErrorActionPreference = 'Stop'
python (Join-Path $PSScriptRoot 'smoke_test.py') @args
exit $LASTEXITCODE
