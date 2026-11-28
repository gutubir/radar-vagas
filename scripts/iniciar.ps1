# Abre o Radar de Vagas em http://localhost:8080
$raiz = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $raiz "backend\target\radar-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $jar)) {
    Push-Location (Join-Path $raiz "backend"); .\mvnw.cmd -q -DskipTests package; Pop-Location
}
Set-Location $raiz
Start-Process "http://localhost:8080"
java -jar $jar
