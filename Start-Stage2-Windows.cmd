@echo off
setlocal
cd /d "%~dp0"
echo AgriChain Stage 2 - local mode with two-step handoffs
echo Fabric requires the separate Linux lab. See docs\STAGE2.md.
set "AGRICHAIN_CONFIRM_HANDOFFS=true"
set "AGRICHAIN_FABRIC_DIR="
set "AGRICHAIN_DB_URL=jdbc:h2:file:./data/stage2;DB_CLOSE_ON_EXIT=FALSE"
call Start-AgriChain.cmd
endlocal
