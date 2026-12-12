#!/bin/bash
set -euo pipefail
umask 077

ordinal="${EUROFLOW_BROKER_ORDINAL:-${HOSTNAME##*-}}"

case "${ordinal}" in
    0|1|2) ;;
    *) echo "Invalid broker ordinal"; exit 1 ;;
esac

node_id="$((ordinal + 1))"
dns="kafka-${ordinal}.kafka.euroflow.svc.cluster.local"
security="/run/kafka-security/${ordinal}"

store_password="$(cat "${security}/store-password")"
broker_jaas="$(cat "${security}/broker-jaas")"

config="/tmp/euroflow-server.properties"

cat > "${config}" <<EOF
process.roles=broker,controller
node.id=${node_id}
controller.quorum.voters=1@kafka-0.kafka.euroflow.svc.cluster.local:29093,2@kafka-1.kafka.euroflow.svc.cluster.local:29093,3@kafka-2.kafka.euroflow.svc.cluster.local:29093
listeners=INTERNAL://:29092,CONTROLLER://:29093
advertised.listeners=INTERNAL://${dns}:29092
listener.security.protocol.map=INTERNAL:SASL_SSL,CONTROLLER:SSL
controller.listener.names=CONTROLLER
inter.broker.listener.name=INTERNAL
sasl.enabled.mechanisms=SCRAM-SHA-512
sasl.mechanism.inter.broker.protocol=SCRAM-SHA-512
listener.name.internal.scram-sha-512.sasl.jaas.config=${broker_jaas}
ssl.keystore.location=${security}/broker.p12
ssl.keystore.type=PKCS12
ssl.keystore.password=${store_password}
ssl.key.password=${store_password}
ssl.truststore.location=${security}/truststore.p12
ssl.truststore.type=PKCS12
ssl.truststore.password=${store_password}
ssl.endpoint.identification.algorithm=https
ssl.client.auth=none
listener.name.controller.ssl.client.auth=required
ssl.enabled.protocols=TLSv1.2,TLSv1.3
authorizer.class.name=org.apache.kafka.metadata.authorizer.StandardAuthorizer
allow.everyone.if.no.acl.found=false
super.users=User:kafka-broker;User:kafka-admin;User:CN=kafka-0,O=EuroFlow;User:CN=kafka-1,O=EuroFlow;User:CN=kafka-2,O=EuroFlow
log.dirs=/var/lib/kafka/data/logs
num.partitions=3
default.replication.factor=3
offsets.topic.replication.factor=3
transaction.state.log.replication.factor=3
transaction.state.log.min.isr=2
min.insync.replicas=2
auto.create.topics.enable=false
unclean.leader.election.enable=false
group.initial.rebalance.delay.ms=0
log.retention.hours=168
EOF

if [ ! -f /var/lib/kafka/data/logs/meta.properties ]; then

    if [ "${EUROFLOW_REQUIRE_EXISTING_STORAGE:-false}" = "true" ]; then
        echo "Existing Kafka storage required; refusing to format."
        exit 1
    fi

    if [ ! -r "${security}/scram-bootstrap" ]; then
        echo "Bootstrap credentials unavailable; refusing to format."
        exit 1
    fi

    args=()

    while IFS= read -r record; do
        if [ -n "${record}" ]; then
            args+=(--add-scram "${record}")
        fi
    done < "${security}/scram-bootstrap"

    if [ "${#args[@]}" -ne 12 ]; then
        echo "Unexpected SCRAM bootstrap credential count."
        exit 1
    fi

    /opt/kafka/bin/kafka-storage.sh format \
        --cluster-id "${CLUSTER_ID}" \
        --config "${config}" \
        "${args[@]}" > /tmp/kafka-format.log 2>&1 || {
            echo "Kafka storage initialization failed."
            exit 1
        }

    rm -f /tmp/kafka-format.log

    echo "Secure Kafka storage initialized."
else
    echo "Existing Kafka storage preserved."
fi

exec /opt/kafka/bin/kafka-server-start.sh "${config}"
