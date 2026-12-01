@echo off
setlocal EnableExtensions
cd /d "%~dp0"

set "JAR="
for %%f in (build\libs\AI-Helper-*.jar) do call :pick "%%~ff"
if not defined JAR (
    echo JAR not found in build\libs. Build the project first: gradlew.bat bootJar
    exit /b 1
)

set "JAVA_EXE="
call :try "%JAVA_HOME%\bin\java.exe"
call :try java
for /d %%d in ("%ProgramFiles%\Eclipse Adoptium\jdk*" "%ProgramFiles%\Java\jdk*" "%ProgramFiles%\Microsoft\jdk*" "%ProgramFiles%\Amazon Corretto\jdk*" "%ProgramFiles%\Zulu\zulu*" "%ProgramFiles%\BellSoft\LibericaJDK*" "%USERPROFILE%\.jdks\*") do call :try "%%~d\bin\java.exe"
if not defined JAVA_EXE (
    echo JDK 21 or newer not found. Set JAVA_HOME to a JDK 21 or newer installation.
    exit /b 1
)

"%JAVA_EXE%" -jar "%JAR%" --cli %*
exit /b %ERRORLEVEL%

:pick
set "NAME=%~nx1"
if not "%NAME:-plain=%"=="%NAME%" exit /b 0
if not defined JAR set "JAR=%~1"
exit /b 0

:try
if defined JAVA_EXE exit /b 0
set "CANDIDATE=%~1"
if "%CANDIDATE:\=%"=="%CANDIDATE%" (
    where %CANDIDATE% >nul 2>&1 || exit /b 0
) else (
    if not exist "%CANDIDATE%" exit /b 0
)
set "MAJOR="
"%CANDIDATE%" -XshowSettings:properties -version 2>&1 | findstr /c:"java.version =" > "%TEMP%\ai-helper-java-version.txt"
for /f "tokens=3 delims==. " %%a in (%TEMP%\ai-helper-java-version.txt) do set "MAJOR=%%a"
del "%TEMP%\ai-helper-java-version.txt" >nul 2>&1
if not defined MAJOR exit /b 0
if %MAJOR% LSS 21 exit /b 0
set "JAVA_EXE=%CANDIDATE%"
exit /b 0
