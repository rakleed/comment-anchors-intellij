#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
ide_path="${1:-/Applications/WebStorm.app}"
if [[ -d "$ide_path/Contents" ]]; then
    ide_path="$ide_path/Contents"
fi
jdk_path="${JAVA_HOME:-$ide_path/jbr/Contents/Home}"
if [[ ! -x "$jdk_path/bin/javac" && -x "$ide_path/jbr/bin/javac" ]]; then
    jdk_path="$ide_path/jbr"
fi
if [[ ! -d "$ide_path/lib" || ! -x "$jdk_path/bin/javac" ]]; then
    echo "Supply an IntelliJ-based IDE installation and set JAVA_HOME to JDK 21 or newer." >&2
    exit 1
fi

version=$(sed -n 's/^[[:space:]]*<version>\([^<]*\)<\/version>.*/\1/p' src/main/resources/META-INF/plugin.xml)
if [[ -z "$version" ]]; then
    echo "Missing plugin version in plugin.xml." >&2
    exit 1
fi

mkdir -p build/distributions
build_dir=$(mktemp -d "$(pwd)/build/local.XXXXXX")
trap 'rm -rf "$build_dir"' EXIT
mkdir -p "$build_dir/classes" "$build_dir/test" "$build_dir/comment-anchors/lib"

"$jdk_path/bin/javac" --release 21 -cp "$ide_path/lib/*" -d "$build_dir/classes" \
    src/main/java/io/github/rakleed/commentanchors/*.java
"$jdk_path/bin/javac" --release 21 -cp "$build_dir/classes" -d "$build_dir/test" \
    src/test/java/io/github/rakleed/commentanchors/AnchorParserTest.java
"$jdk_path/bin/java" -ea -cp "$build_dir/classes:$build_dir/test" io.github.rakleed.commentanchors.AnchorParserTest

cp -R src/main/resources/. "$build_dir/classes/"
cp LICENSE "$build_dir/classes/META-INF/LICENSE"
(cd "$build_dir/classes" && zip -q -r "$build_dir/comment-anchors/lib/comment-anchors.jar" .)
(cd "$build_dir" && zip -q -r "comment-anchors-$version.zip" comment-anchors)
mv "$build_dir/comment-anchors-$version.zip" "build/distributions/comment-anchors-$version.zip"
echo "Built build/distributions/comment-anchors-$version.zip"
