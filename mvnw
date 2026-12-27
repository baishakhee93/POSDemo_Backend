#!/bin/sh
set -e

if [ -z "$JAVA_HOME" ] && [ -d "/c/Program Files/Java/jdk-17.0.20.1" ]; then
  export JAVA_HOME="/c/Program Files/Java/jdk-17.0.20.1"
fi

MAVEN_VERSION="3.9.9"
MAVEN_URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/${MAVEN_VERSION}/apache-maven-${MAVEN_VERSION}-bin.tar.gz"
WRAPPER_DIST_DIR="${HOME}/.m2/wrapper/dists/apache-maven-${MAVEN_VERSION}"
MAVEN_HOME="${WRAPPER_DIST_DIR}/apache-maven-${MAVEN_VERSION}"
MVN_BIN="${MAVEN_HOME}/bin/mvn"

if [ ! -x "$MVN_BIN" ]; then
  echo "Downloading Apache Maven ${MAVEN_VERSION}..."
  mkdir -p "$WRAPPER_DIST_DIR"
  TAR_FILE="${WRAPPER_DIST_DIR}/apache-maven-${MAVEN_VERSION}-bin.tar.gz"
  curl -fsSL "$MAVEN_URL" -o "$TAR_FILE"
  tar -xzf "$TAR_FILE" -C "$WRAPPER_DIST_DIR"
  rm -f "$TAR_FILE"
fi

exec "$MVN_BIN" "$@"
