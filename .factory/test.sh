# Wie das Test-Gate der CI. Die Tests laufen gegen die Postgres aus .factory/compose.yaml,
# die im Laufnetzwerk unter ihrem Servicenamen erreichbar ist.
set -euo pipefail
export TEST_DATASOURCE_URL=jdbc:postgresql://postgres:5432/elternsprechtag_test
./mvnw -B verify
