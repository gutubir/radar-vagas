# Cria uma tarefa no Agendador do Windows que coleta vagas todo dia às 8h e às 18h, mesmo com o Radar fechado.
# Se o computador estiver desligado às 8h, a coleta roda assim que ele ligar.
# Rode uma vez:
#   powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1
# Para remover:
#   Unregister-ScheduledTask -TaskName "Radar de Vagas - coleta" -Confirm:$false
$raiz = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $raiz "backend\target\radar-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $jar)) {
    Write-Host "Gerando o .jar primeiro..."
    Push-Location (Join-Path $raiz "backend"); .\mvnw.cmd -q -DskipTests package; Pop-Location
}
$rodar = Join-Path $raiz "scripts\rodar.cmd"
$log = Join-Path $raiz "dados\coleta.log"
$acao = New-ScheduledTaskAction -Execute "cmd.exe" -Argument "/c `"`"$rodar`" --coletar >> `"$log`" 2>&1`"" `
    -WorkingDirectory $raiz
$quando = @((New-ScheduledTaskTrigger -Daily -At 08:00), (New-ScheduledTaskTrigger -Daily -At 18:00))
$opcoes = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -ExecutionTimeLimit (New-TimeSpan -Minutes 30)
Register-ScheduledTask -TaskName "Radar de Vagas - coleta" -Action $acao -Trigger $quando -Settings $opcoes `
    -Description "Busca vagas novas para o Radar de Vagas (Gupy, Remotar, GitHub, Google Vagas)." -Force | Out-Null
Write-Host "Pronto: coleta diária às 08:00 e às 18:00 (ou quando o PC ligar). Log em dados\coleta.log"
