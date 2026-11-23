@echo off
setlocal

rem Start Eureka server
start "Eureka" cmd /c "cd backend\backend\eureka && mvn spring-boot:run"

rem Give Eureka a moment to start
timeout /t 5 >nul

rem Start Gateway server
start "Gateway" cmd /c "cd backend\backend\gateway && mvn spring-boot:run"

endlocal
