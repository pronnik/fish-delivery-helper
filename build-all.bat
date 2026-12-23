@echo off
chcp 65001 >nul
cd /d "%~dp0"
rem --- Gradle/Loom needs JDK 25+. Find one automatically if JAVA_HOME points to an older Java. ---
set "FOUND="
for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-25*" "%ProgramFiles%\Eclipse Adoptium\jdk-26*" "%ProgramFiles%\Eclipse Adoptium\jdk-27*" "%ProgramFiles%\Java\jdk-25*" "%ProgramFiles%\Java\jdk-26*" "%ProgramFiles%\Java\jdk-27*" "%ProgramFiles%\Microsoft\jdk-25*" "%ProgramFiles%\Microsoft\jdk-26*" "%ProgramFiles%\Microsoft\jdk-27*" "%ProgramFiles%\Zulu\zulu-25*" "%ProgramFiles%\Zulu\zulu-26*" "%ProgramFiles%\Zulu\zulu-27*" "%ProgramFiles%\BellSoft\jdk-25*" "%ProgramFiles%\BellSoft\jdk-26*" "%ProgramFiles%\BellSoft\jdk-27*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-25*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-26*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-27*") do (
  if exist "%%~D\bin\java.exe" set "FOUND=%%~D"
)
if defined FOUND (
  set "JAVA_HOME=%FOUND%"
  set "PATH=%FOUND%\bin;%PATH%"
  echo Using JDK: %FOUND%
) else (
  echo [!] JDK 25 not found in Program Files. Using JAVA_HOME=%JAVA_HOME%
)
echo === Java version ===
java -version
if errorlevel 1 (
  echo.
  echo [ERROR] Java not found. Install JDK 21 ^(e.g. https://adoptium.net^) and try again.
  pause
  exit /b 1
)
echo.
echo === Building 1.21.11 ===
call gradlew.bat build -Pmc=1.21.11 --stacktrace > build-log-1.21.11.txt 2>&1
if errorlevel 1 goto fail11
echo === Building 1.21.10 ===
call gradlew.bat build -Pmc=1.21.10 --stacktrace > build-log-1.21.10.txt 2>&1
if errorlevel 1 goto fail10
echo.
echo Done: build\1.21.11\libs and build\1.21.10\libs
pause
exit /b 0

:fail11
echo [ERROR] Build for 1.21.11 failed. Log: build-log-1.21.11.txt
type build-log-1.21.11.txt | more
pause
exit /b 1

:fail10
echo [ERROR] Build for 1.21.10 failed. Log: build-log-1.21.10.txt
type build-log-1.21.10.txt | more
pause
exit /b 1
