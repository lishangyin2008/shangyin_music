# Match the build job. The runner default (JDK 25) produced a different classes.dex.
if [[ -n "${JAVA_HOME_21_X64:-}" ]]; then
    export JAVA_HOME="$JAVA_HOME_21_X64"
    export PATH="$JAVA_HOME/bin:$PATH"
elif [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if ! java -version 2>&1 | grep -E 'version "21[.]'; then
    echo "Set JAVA_HOME to JDK 21 for candidate-compatible emulator builds." >&2
    exit 1
fi
