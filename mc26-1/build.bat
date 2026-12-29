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
java -version
echo.
echo === Building Fish Delivery Helper for 26.1.2 ===
call gradlew.bat --stop >nul 2>&1
call gradlew.bat build --stacktrace > build-log.txt 2>&1
if errorlevel 1 (
  echo [ERROR] Build failed. Log: build-log.txt
  type build-log.txt | more
  pause
  exit /b 1
)
echo Done: build\libs\fish-delivery-helper-1.2.0+mc26.1.2.jar
pause
