@echo off
echo ============================================
echo 🔍 Checking and killing existing processes on ports 8080 and 5000...
echo ============================================

:: Kill anything using port 8080
for /f "tokens=5" %%a in ('netstat -ano ^| findstr :8080') do taskkill /PID %%a /F >nul 2>&1

:: Kill anything using port 5000
for /f "tokens=5" %%a in ('netstat -ano ^| findstr :5000') do taskkill /PID %%a /F >nul 2>&1

echo ============================================
echo 🚀 Starting Node.js dashboard...
echo ============================================
cd node-dashboard
start /B node server.js
cd ..

echo ============================================
echo 🚀 Starting Java Server...
echo ============================================
cd main-java-server
start /B mvn compile exec:java -Dexec.mainClass=com.servermanagement.ServerApp
cd ..

:: ⏳ Wait for the Java Server to start by checking if port 5000 is listening.
echo ⏳ Waiting for Java Server to initialize on port 5000...
:wait_for_server
netstat -an | findstr ":5000" | findstr "LISTENING" >nul
if errorlevel 1 (
    echo. Port 5000 not yet listening. Waiting 2 seconds...
    timeout /t 2 >nul
    goto wait_for_server
)
echo. ✅ Port 5000 is now listening.

echo ============================================
echo 🚀 Starting Java Client...
echo ============================================
cd java-client
start /B mvn compile exec:java -Dexec.mainClass=com.servermanagement.ClientApp
cd ..

echo ============================================
echo 🌍 Opening browser...
echo ============================================
start "" "http://localhost:8080"

echo ✅ All services started.
pause