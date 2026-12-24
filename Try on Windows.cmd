@echo off
cd /d "%~dp0"
set "JAVAW=javaw.exe"
for /d %%J in (".tools\java\jdk*") do set "JAVAW=%%~fJ\bin\javaw.exe"
if not exist "build\test\mx\punto\Try.class" (
    python build.py --test
    if errorlevel 1 exit /b 1
)
"%JAVAW%" -Djava.library.path=build/lib/host -cp build/test mx.punto.Try
