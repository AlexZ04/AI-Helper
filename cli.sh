#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

jar=""
for candidate in build/libs/AI-Helper-*.jar; do
  case "$candidate" in *-plain.jar) continue ;; esac
  jar="$candidate"
  break
done
if [ -z "$jar" ]; then
  echo "JAR не найден в build/libs. Сначала соберите проект: ./gradlew bootJar" >&2
  exit 1
fi

java_major() {
  "$1" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.version *= *\([0-9]*\).*/\1/p' | head -n 1
}

candidates=("${JAVA_HOME:+$JAVA_HOME/bin/java}" java)
case "$(uname -s)" in
  Linux*) candidates+=(/usr/lib/jvm/*/bin/java /opt/java/*/bin/java "$HOME"/.sdkman/candidates/java/current/bin/java "$HOME"/.jdks/*/bin/java) ;;
  Darwin*) candidates+=(/Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java "$HOME"/.sdkman/candidates/java/current/bin/java "$HOME"/.jdks/*/bin/java) ;;
  *) candidates+=("$HOME"/.jdks/*/bin/java) ;;
esac

java_exe=""
for candidate in "${candidates[@]}"; do
  [ -n "$candidate" ] || continue
  command -v "$candidate" >/dev/null 2>&1 || continue
  major="$(java_major "$candidate" || true)"
  if [ -n "$major" ] && [ "$major" -ge 21 ]; then
    java_exe="$candidate"
    break
  fi
done
if [ -z "$java_exe" ]; then
  echo "Java 21 или новее не найдена. Задайте JAVA_HOME на нужный JDK." >&2
  exit 1
fi

exec "$java_exe" -jar "$jar" --cli "$@"
