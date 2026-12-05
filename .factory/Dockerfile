# Anteil des Elternsprechtags an der Umgebung eines Spec-Laufs der Software Factory
# (openClassware/factory, docs/onboarding.md). Die Version des Basis-Images gibt die Factory vor.
ARG FACTORY_BASE=factory-base
FROM ${FACTORY_BASE}

# JDK 25 wie in der CI (Temurin). Debian trixie hat kein JDK 25 im Hauptarchiv; das JDK kommt
# deshalb aus dem offiziellen Temurin-Image. Der Build läuft im Docker-Daemon des Hosts, braucht
# also keinen Eintrag in der Allowlist.
COPY --from=eclipse-temurin:25-jdk /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"
