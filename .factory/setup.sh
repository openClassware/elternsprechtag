# Lädt Maven (über den Wrapper) und alle Abhängigkeiten und Plugins des Builds, ohne Tests.
set -euo pipefail
./mvnw -B -DskipTests verify
