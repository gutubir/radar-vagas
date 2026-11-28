@echo off
rem Abre o Radar de Vagas (http://localhost:8080). Com --coletar, só coleta e sai.
rem jdk.net.unixdomain.tmpdir: o Java 17 no Windows falha se a pasta TEMP tiver caminho longo.
cd /d "%~dp0.."
if not exist dados mkdir dados
java "-Djdk.net.unixdomain.tmpdir=%~dp0..\dados" -jar "backend\target\radar-0.0.1-SNAPSHOT.jar" %*
