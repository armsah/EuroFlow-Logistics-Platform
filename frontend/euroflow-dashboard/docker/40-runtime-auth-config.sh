#!/bin/sh

set -eu

validate_uuid() {
    name="$1"
    value="$2"

    if ! printf '%s\n' "$value" |
        grep -Eq '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    then
        printf 'Invalid or missing runtime configuration: %s\n' "$name" >&2
        exit 1
    fi
}

validate_uuid ENTRA_TENANT_ID "${ENTRA_TENANT_ID:-}"
validate_uuid ENTRA_SPA_CLIENT_ID "${ENTRA_SPA_CLIENT_ID:-}"
validate_uuid ENTRA_API_CLIENT_ID "${ENTRA_API_CLIENT_ID:-}"

umask 077

mkdir -p /tmp/euroflow

temporary_file="$(mktemp /tmp/euroflow/auth-config.XXXXXX)"

trap 'rm -f "$temporary_file"' EXIT

printf '{"tenantId":"%s","clientId":"%s","apiClientId":"%s"}\n' \
    "$ENTRA_TENANT_ID" \
    "$ENTRA_SPA_CLIENT_ID" \
    "$ENTRA_API_CLIENT_ID" \
    > "$temporary_file"

mv "$temporary_file" /tmp/euroflow/auth-config.json

printf 'EuroFlow runtime authentication configuration initialized.\n'
