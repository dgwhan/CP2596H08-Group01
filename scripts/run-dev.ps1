param(
    [switch]$ForceImport
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $RepoRoot

# Load DB_USERNAME / DB_PASSWORD from .env if present
$DbUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { "postgres" }
$DbPassword = if ($env:DB_PASSWORD) { $env:DB_PASSWORD } else { "postgres" }
$DbName = "logistics"

$EnvFile = Join-Path $RepoRoot ".env"
if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match '^\s*([^#][^=]+?)\s*=\s*(.*)\s*$') {
            $key = $matches[1].Trim()
            $val = $matches[2].Trim()
            if ($key -eq "DB_USERNAME" -and $val) { $DbUser = $val }
            if ($key -eq "DB_PASSWORD" -and $val) { $DbPassword = $val }
        }
    }
}

$env:PGPASSWORD = $DbPassword

$UseLocalPsql = [bool](Get-Command psql -ErrorAction SilentlyContinue)
$SeedDir = Join-Path $RepoRoot "src/main/resources/db/seed-data"
$ImportScript = Join-Path $SeedDir "import_vn_units.psql"

function Invoke-DbQuery([string]$Sql) {
    if ($UseLocalPsql) {
        return & psql -h localhost -U $DbUser -d $DbName -tAc $Sql 2>$null
    }
    return & docker compose exec -T db psql -U $DbUser -d $DbName -tAc $Sql 2>$null
}

$HasWardTable = (Invoke-DbQuery "SELECT to_regclass('public.ward_catalog') IS NOT NULL;") -eq "t"

if ($HasWardTable) {
    $WardCount = [int]((Invoke-DbQuery "SELECT COUNT(*) FROM ward_catalog;") | Select-Object -First 1)
    if ($ForceImport -or $WardCount -ne 3321) {
        Write-Host "Importing 34 provinces and 3,321 wards..." -ForegroundColor Cyan

        if ($UseLocalPsql) {
            & psql -h localhost -U $DbUser -d $DbName -f $ImportScript
        } else {
            & docker compose cp $SeedDir db:/tmp/seed-data
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
            $DockerSql = (Get-Content $ImportScript -Raw).Replace(
                'src/main/resources/db/seed-data',
                '/tmp/seed-data'
            )
            $DockerSql | & docker compose exec -T db psql -U $DbUser -d $DbName
        }

        if ($LASTEXITCODE -ne 0) {
            Write-Error "Failed to import provinces/wards."
            exit $LASTEXITCODE
        }
        Write-Host "Imported provinces and wards successfully." -ForegroundColor Green
    } else {
        Write-Host "ward_catalog already has 3,321 rows. Skipping import (use -ForceImport to re-import)." -ForegroundColor DarkGray
    }
} else {
    Write-Host "ward_catalog table not found yet (fresh DB). Starting Spring Boot to initialize schema..." -ForegroundColor Yellow
}

& .\mvnw.cmd spring-boot:run
exit $LASTEXITCODE
