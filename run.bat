@echo off
rem Learn Magic launcher.
rem Starts the newest downloaded LearnMagic-*.jar next to this file (release or in-game update),
rem or falls back to the Gradle run task when no built jar is present (development mode).
cd /d "%~dp0"
set "JAR="
for /f "delims=" %%F in ('dir /b /o-n LearnMagic-*.jar 2^>nul') do if not defined JAR set "JAR=%%F"
if defined JAR (
  start "" javaw -jar "%JAR%" %*
  exit /b 0
)
call gradlew.bat :desktop:run %*
