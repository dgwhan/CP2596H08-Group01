$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $RepoRoot

& .\mvnw.cmd spring-boot:run
exit $LASTEXITCODE
