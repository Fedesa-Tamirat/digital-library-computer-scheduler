@echo off
setlocal
echo === Building Digital Library Computer Scheduling System ===
if not exist "target\classes" mkdir "target\classes"
dir /s /b "src\main\java\*.java" > sources.txt
javac --release 17 -encoding UTF-8 -d "target\classes" @sources.txt
if errorlevel 1 (
    del sources.txt
    echo Build failed. Ensure JDK 17+ is on PATH.
    pause
    exit /b 1
)
del sources.txt
echo Launching application...
java -cp "target\classes" ui.MainDashboardFrame
