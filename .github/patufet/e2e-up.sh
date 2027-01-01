#!/usr/bin/env bash
# patufet e2e hook: starts the application, waits for it and loads the sample data
# https://github.com/jmformenti/patufet/blob/main/docs/e2e.md
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

# the videos need ffmpeg, as in ci.yml
command -v ffmpeg > /dev/null || { sudo apt-get update && sudo apt-get install -y --no-install-recommends ffmpeg; }
export COREPACK_ENABLE_DOWNLOAD_PROMPT=0
corepack enable

# run_dev.sh waits only 60 seconds for the backend, so download and build everything first
mvn -B -q install -DskipTests -DskipITs -Dasciidoctor.skip=true --no-transfer-progress -f backend/pom.xml
mvn -B -q install -DskipTests --no-transfer-progress -f cli/pom.xml

./run_dev.sh --reset

# run_dev.sh does not check that the items were loaded
api=http://localhost:8080/api
token=$(curl -sf -X POST "$api/auth/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"changeme"}' | jq -r .token)
id=$(curl -sf -H "Authorization: Bearer $token" "$api/dataset/name/test" | jq -r .id)
items=$(curl -sf -H "Authorization: Bearer $token" "$api/dataset/$id/item" | jq -r .page.totalElements)
echo "Items in the test dataset: $items"
[ "$items" -gt 0 ]

{
  echo "APP_URL=http://localhost:3000"
  echo "ADMIN_USERNAME=admin"
  echo "ADMIN_PASSWORD=changeme"
  echo "DATASET=test"
} >> "$PATUFET_E2E_ENV"
