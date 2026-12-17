#!/bin/sh
set -eu

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
java_command=java
if [ -n "${JAVA_HOME:-}" ]; then
    java_command="$JAVA_HOME/bin/java"
fi

source_dir="$project_dir/game/src"
"$java_command" --module jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -Xlint:-options -encoding UTF-8 \
    -d "$build_dir" "$source_dir"/main/java/com/betweenthelines/game/*.java \
    "$source_dir"/test/java/com/betweenthelines/game/GameChecks.java
"$java_command" -cp "$build_dir" com.betweenthelines.game.GameChecks
