#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
command -v jpackage >/dev/null || { echo "jpackage not found. Add your JDK 17+ bin folder to PATH."; exit 1; }
bash build-jar.sh
rm -rf release
mkdir -p release/input
cp cppstudio.jar release/input/
jpackage --type app-image --name CppStudio --app-version 1.0 --input release/input \
  --main-jar cppstudio.jar --main-class com.cppstudio.Main --dest release/app
jar --create --no-manifest --file release/CppStudio-0.1-windows.zip -C release/app .
echo "EXE:  release/app/CppStudio/CppStudio.exe"
echo "Share: release/CppStudio-0.1-windows.zip"
