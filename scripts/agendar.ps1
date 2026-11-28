# Cria uma tarefa no Agendador do Windows que coleta vagas todo dia às 8h,
# mesmo com o Radar fechado. Rode uma vez:
#   powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1
# Para remover:
#   schtasks /Delete /TN "Radar de Vagas - coleta" /F
$raiz = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $raiz "backend\target\radar-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $jar)) {
    Write-Host "Gerando o .jar primeiro..."
    Push-Location (Join-Path $raiz "backend"); .\mvnw.cmd -q -DskipTests package; Pop-Location
}
$rodar = Join-Path $raiz "scripts\rodar.cmd"
$log = Join-Path $raiz "dados\coleta.log"
$acao = "cmd /c `"`"$rodar`" --coletar >> `"$log`" 2>&1`""
schtasks /Create /TN "Radar de Vagas - coleta" /SC DAILY /ST 08:00 /TR $acao /F
Write-Host "Pronto: coleta diária às 08:00. Log em dados\coleta.log"
