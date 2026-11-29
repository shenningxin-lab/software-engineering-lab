$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
Push-Location (Join-Path $projectRoot 'frontend')
try {
    if (!(Test-Path -LiteralPath 'node_modules')) { npm.cmd ci; if ($LASTEXITCODE) { throw 'npm ci failed' } }
    npm.cmd run generate:types; if ($LASTEXITCODE) { throw 'Type generation failed' }
    npm.cmd run build; if ($LASTEXITCODE) { throw 'Frontend build failed' }
} finally { Pop-Location }
$staticPath = Join-Path $projectRoot 'backend/src/main/resources/static'
Copy-Item -LiteralPath (Join-Path $projectRoot 'contracts/openapi.yaml') -Destination (Join-Path $staticPath 'openapi.json') -Force
Copy-Item -Path (Join-Path $projectRoot 'frontend/dist/*') -Destination $staticPath -Recurse -Force
Push-Location (Join-Path $projectRoot 'backend')
try {
    mvn.cmd -s settings.xml package; if ($LASTEXITCODE) { throw 'Backend build or tests failed' }
} finally { Pop-Location }
Write-Host 'Build complete: backend/target/takeaway-1.0.0.jar'
