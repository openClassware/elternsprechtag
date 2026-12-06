# syntax=docker/dockerfile:1

# ---------------------------------------------------------------------------
# Stage 1: Build
# JDK 25 + Maven (via wrapper) build the Vaadin production JAR. The heavy
# frontend bundling step runs here on the build host/runner through the
# `production` profile — not at runtime in the container.
# ---------------------------------------------------------------------------
# Maintain the Java version in one place (build and runtime stage share it).
ARG JAVA_VERSION=25

FROM eclipse-temurin:${JAVA_VERSION}-jdk AS build
WORKDIR /app

# First copy only wrapper + POM, so that the dependency layer is cached and does
# not have to be resolved anew on every change to the source code.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -Pproduction dependency:go-offline || true

# Copy the source code and build the production JAR.
COPY src/ src/
# The commit SHA reaches the build as the Maven property `revision` (build information for the
# version display). Without the build argument the application shows "Entwicklungsstand".
ARG REVISION=""
RUN ./mvnw -B -Pproduction clean package -DskipTests ${REVISION:+-Drevision="${REVISION}"}

# ---------------------------------------------------------------------------
# Stage 2: Runtime
# Slim JRE image with exclusively the finished fat JAR.
# ---------------------------------------------------------------------------
FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime
WORKDIR /app

# The same SHA as OCI label, readable with `docker inspect` (empty without the build argument).
ARG REVISION=""
LABEL org.opencontainers.image.revision="${REVISION}"

# Run as non-root (minimize the attack surface).
RUN useradd --system --user-group --no-create-home app
# Writable directory for an optional log file (LOGGING_FILE_NAME). Without the variable it stays
# empty, and the application logs only to standard output as before. A volume that is mounted here
# takes over the owner `app` from this directory when it is first created.
RUN mkdir /app/logs && chown app:app /app/logs
USER app

# spring-boot-repackage leaves exactly one *.jar behind (the original becomes *.jar.original).
COPY --from=build --chown=app:app /app/target/*.jar app.jar

EXPOSE 8080

# SPRING_PROFILES_ACTIVE (the deploy sets `demo`) and the remaining configuration are
# resolved at runtime from environment variables (see application.properties).
ENTRYPOINT ["java", "-jar", "app.jar"]
