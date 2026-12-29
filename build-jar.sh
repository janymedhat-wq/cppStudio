#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
ls lib/*.jar >/dev/null 2>&1 || { echo "Run 'bash run.sh' once first."; exit 1; }
rm -rf dist cppstudio.jar
mkdir dist
for j in lib/*.jar; do (cd dist && jar xf "../$j"); done
rm -rf dist/META-INF/MANIFEST.MF dist/META-INF/versions dist/module-info.class
javac --release 17 -encoding UTF-8 -cp dist -d dist $(find src -name '*.java')
jar --create --file cppstudio.jar --main-class com.cppstudio.Main -C dist .
echo "Created cppstudio.jar. Run it with: java -jar cppstudio.jar"
