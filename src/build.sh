#!/bin/bash
set -eu
cd "$(dirname "$0")"
B="/Applications/Bitwig Studio.app/Contents"
JAVA="$B/PlugIns/JavaVM-$(uname -m).bundle/Contents/Home/bin/java"
if [ ! -x "$JAVA" ]; then JAVA="$B/PlugIns/JavaVM-x64.bundle/Contents/Home/bin/java"; fi
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
ECJ="${ECJ:-$WORK/ecj.jar}"
if [ ! -f "$ECJ" ]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.41.0/ecj-3.41.0.jar -o "$ECJ"
fi
echo "47bda183cd94a8bdb704f5b35690224f75b7d2fb563c8b8f9bbcfab987c3029b  $ECJ" | shasum -a 256 -c -
mkdir -p "$WORK/classes/META-INF/services"
echo movestudio.MoveStudio > "$WORK/classes/META-INF/services/com.bitwig.extension.ExtensionDefinition"
"$JAVA" -jar "$ECJ" -proc:none -22 -encoding UTF-8 -cp "$B/Java/bitwig.jar" -d "$WORK/classes" *.java
"$JAVA" -ea -cp "$WORK/classes:$B/Java/bitwig.jar:$B/Java/libs.jar" movestudio.Check
(cd "$WORK/classes"; /usr/bin/zip -X -q -r "$WORK/Bitwig Move Studio.bwextension" META-INF movestudio -x 'movestudio/Check*.class')
cp "$WORK/Bitwig Move Studio.bwextension" ../
