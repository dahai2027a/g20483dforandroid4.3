@echo off
REM ============================================================
REM  3D 2048 (4x4x4) manual build script - NO Gradle/AGP needed
REM  Uses Android SDK CLI: aapt2 + javac + d8 + zipalign + apksigner
REM  Output: 2048-3D-debug.apk
REM ============================================================
setlocal enabledelayedexpansion

REM ---------- config ----------
set "SDK=H:\sdk"
set "BT=%SDK%\build-tools\35.0.0"
set "PLATFORM=%SDK%\platforms\android-36"
set "JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.11.9-hotspot"
set "PATH=%JAVA_HOME%\bin;%BT%;%PATH%"

set "OUT=build"
set "PKG=2048-3D-debug.apk"

REM ---------- checks ----------
if not exist "%BT%\aapt2.exe" ( echo [ERR] aapt2 not found: %BT% & exit /b 1 )
if not exist "%PLATFORM%\android.jar" ( echo [ERR] android.jar not found: %PLATFORM% & exit /b 1 )
if not exist "%JAVA_HOME%\bin\javac.exe" ( echo [ERR] javac not found: %JAVA_HOME% & exit /b 1 )

if exist "%OUT%" rmdir /s /q "%OUT%"
mkdir "%OUT%\gen" 2>nul
mkdir "%OUT%\classes" 2>nul

echo.
echo [1/6] aapt2 link (resources + R.java)
"%BT%\aapt2.exe" link --manifest AndroidManifest.xml -I "%PLATFORM%\android.jar" --min-sdk-version 14 --target-sdk-version 15 -o "%OUT%\base.apk" --java "%OUT%\gen" --auto-add-overlay
if errorlevel 1 ( echo [ERR] aapt2 link failed & exit /b 1 )

echo.
echo [2/6] collect sources
if exist "%OUT%\sources.txt" del "%OUT%\sources.txt"
for /r "src" %%f in (*.java) do echo %%f>> "%OUT%\sources.txt"
for /r "%OUT%\gen" %%f in (*.java) do echo %%f>> "%OUT%\sources.txt"
if not exist "%OUT%\sources.txt" ( echo [ERR] no .java sources found & exit /b 1 )

echo.
echo [3/6] javac
"%JAVA_HOME%\bin\javac.exe" -source 1.8 -target 1.8 -encoding UTF-8 -nowarn -cp "%PLATFORM%\android.jar" -d "%OUT%\classes" "@%OUT%\sources.txt"
if errorlevel 1 ( echo [ERR] javac failed & exit /b 1 )

echo.
echo [4/6] d8 (min-api 14)
"%JAVA_HOME%\bin\jar.exe" cf "%OUT%\classes.jar" -C "%OUT%\classes" .
call "%BT%\d8.bat" --min-api 14 --lib "%PLATFORM%\android.jar" --output "%OUT%" "%OUT%\classes.jar"
if errorlevel 1 ( echo [ERR] d8 failed & exit /b 1 )
if not exist "%OUT%\classes.dex" ( echo [ERR] classes.dex not generated & exit /b 1 )

echo.
echo [5/6] assemble + zipalign
copy /y "%OUT%\base.apk" "%OUT%\unsigned.apk" >nul
pushd "%OUT%"
"%BT%\aapt.exe" add unsigned.apk classes.dex
if errorlevel 1 ( popd & echo [ERR] aapt add failed & exit /b 1 )
popd
"%BT%\zipalign.exe" -f -p 4 "%OUT%\unsigned.apk" "%OUT%\aligned.apk"
if errorlevel 1 ( echo [ERR] zipalign failed & exit /b 1 )

echo.
echo [6/6] apksigner sign (v1+v2)
if not exist "debug.keystore" (
  echo generating debug keystore...
  "%JAVA_HOME%\bin\keytool.exe" -genkeypair -v -keystore "debug.keystore" -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US"
  if errorlevel 1 ( echo [ERR] keystore gen failed & exit /b 1 )
)
del /q "%PKG%" 2>nul
call "%BT%\apksigner.bat" sign --ks "debug.keystore" --ks-pass pass:android --key-pass pass:android --out "%PKG%" "%OUT%\aligned.apk"
if errorlevel 1 ( echo [ERR] apksigner failed & exit /b 1 )

echo.
echo ========================================
echo  BUILD OK: %PKG%
for %%A in ("%PKG%") do echo  size: %%~zA bytes
echo  path: %CD%\%PKG%
echo ========================================
endlocal
