#!/bin/bash
DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" >/dev/null 2>&1 && pwd )"
export HOME="$DIR/tmp_home"
export ANDROID_USER_HOME="$DIR/tmp_home/.android"
export GRADLE_USER_HOME="$DIR/gradle_home"
exec "$DIR/gradle-dist/bin/gradle" "$@"
