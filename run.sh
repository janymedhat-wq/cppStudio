#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
mkdir -p lib
get() {  # download a jar once
  [ -f "lib/${1##*/}" ] && return
  curl -fL -o lib/part "https://repo1.maven.org/maven2/$1"
  mv lib/part "lib/${1##*/}"
}
get com/fifesoft/rsyntaxtextarea/3.4.0/rsyntaxtextarea-3.4.0.jar
get com/formdev/flatlaf/3.4.1/flatlaf-3.4.1.jar
get com/fifesoft/autocomplete/3.3.1/autocomplete-3.3.1.jar
rm -rf out
javac --release 17 -encoding UTF-8 -cp "lib/*" -d out $(find src -name '*.java')
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=';' ;; *) SEP=':' ;; esac
java -cp "out${SEP}lib/*" com.cppstudio.Main
