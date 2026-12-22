$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (-not (Test-Path -LiteralPath '.env')) {
        $senha = [guid]::NewGuid().ToString('N')
        @("MINIO_ROOT_USER=fiapxlocal", "MINIO_ROOT_PASSWORD=$senha") |
            Out-File -FilePath .env -Encoding ascii -NoClobber
    }
    docker compose -f compose.minio.yaml up -d --wait minio
    if ($LASTEXITCODE -ne 0) { throw 'MinIO não iniciou.' }
    docker compose -f compose.minio.yaml run --rm --no-deps buckets
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar os buckets.' }
    Write-Host 'Console: http://127.0.0.1:19001 | Login no arquivo .env'
} finally {
    Pop-Location
}
