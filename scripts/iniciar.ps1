# Abre o Radar de Vagas em http://localhost:8080 (gera o .jar na primeira vez).
$raiz = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $raiz "backend\target\radar-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $jar)) {
    Write-Host "Gerando o .jar (só na primeira vez, leva uns minutos)..."
    Push-Location (Join-Path $raiz "backend"); .\mvnw.cmd -q -DskipTests package; Pop-Location
}
Start-Job { Start-Sleep 8; Start-Process "http://localhost:8080" } | Out-Null
& (Join-Path $raiz "scripts\rodar.cmd")
