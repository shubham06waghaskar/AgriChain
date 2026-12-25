@echo off
setlocal
cd /d "%~dp0"
where java >nul 2>&1
if errorlevel 1 (
  echo Install a Java 17 JDK and reopen this launcher.
  echo https://adoptium.net/temurin/releases/?version=17
  pause
  exit /b 1
)
if not defined PORT set "PORT=8080"
if not exist "target\AgriChain.jar" (
  echo Building AgriChain with the Maven Wrapper. First build requires internet access.
  call mvnw.cmd -B -ntp verify
  if errorlevel 1 goto failed
)
echo Starting AgriChain. Wait for the application to start.
echo If the browser does not open, visit http://localhost:%PORT%/
echo Keep this window open. Press Ctrl+C to stop.
start "" /b powershell.exe -NoProfile -Command "$url='http://localhost:'+ $env:PORT + '/'; for($i=0; $i -lt 90; $i++){try{if((Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -Uri $url).StatusCode -eq 200){Start-Process $url; break}}catch{}; Start-Sleep -Seconds 1}" >nul 2>&1
java -jar "target\AgriChain.jar"
if errorlevel 1 goto failed
exit /b 0
:failed
echo Check the Java version, build output and port availability above.
pause
exit /b 1
