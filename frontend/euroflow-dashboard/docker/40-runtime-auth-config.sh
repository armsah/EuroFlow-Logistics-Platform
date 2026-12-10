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

# Discover the container runtime DNS resolver.
dns_resolver="$(awk '/^nameserver / {print $2; exit}' /etc/resolv.conf)"

if ! printf '%s\n' "$dns_resolver" |
    grep -Eq '^([0-9]{1,3}\.){3}[0-9]{1,3}$'
then
    printf 'Missing or unsupported IPv4 DNS resolver.\n' >&2
    exit 1
fi

dns_search="$(awk '/^search / {print $2; exit}' /etc/resolv.conf)"

printf 'resolver %s valid=10s ipv6=off;\n' \
    "$dns_resolver" > /tmp/euroflow/resolver.conf

if printf '%s\n' "$dns_search" |
    grep -Eq '^[a-z0-9-]+\.svc\.[a-z0-9.-]+$'
then
    service_suffix=".$dns_search"
else
    service_suffix=""
fi

printf 'set $order_backend http://order-service%s:8081;\n' \
    "$service_suffix" > /tmp/euroflow/upstreams.conf

printf 'set $inventory_backend http://inventory-service%s:8083;\n' \
    "$service_suffix" >> /tmp/euroflow/upstreams.conf

printf 'set $shipment_backend http://shipment-service%s:8084;\n' \
    "$service_suffix" >> /tmp/euroflow/upstreams.conf

printf 'EuroFlow runtime DNS resolver initialized: %s\n' "$dns_resolver"
