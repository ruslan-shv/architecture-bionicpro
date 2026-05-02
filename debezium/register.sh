#!/bin/bash
# Wait for Debezium Connect to be ready, then register the CRM connector.

CONNECT_URL="http://debezium:8083"
MAX_RETRIES=30

echo "Waiting for Debezium Connect to start..."
for i in $(seq 1 $MAX_RETRIES); do
  if curl -s "$CONNECT_URL/connectors" > /dev/null 2>&1; then
    echo "Debezium Connect is ready."
    break
  fi
  echo "  Attempt $i/$MAX_RETRIES — not ready yet..."
  sleep 5
done

echo "Registering CRM PostgreSQL connector..."
curl -X POST "$CONNECT_URL/connectors" \
  -H "Content-Type: application/json" \
  -d @/debezium/register-connector.json

echo ""
echo "Connector status:"
curl -s "$CONNECT_URL/connectors/crm-postgres-connector/status" | python3 -m json.tool 2>/dev/null || true
