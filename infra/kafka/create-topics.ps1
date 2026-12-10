$ErrorActionPreference = "Stop"

$topics = @(
    "euroflow.order.created.v1",
    "euroflow.inventory.reserved.v1",
    "euroflow.inventory.rejected.v1",
    "euroflow.inventory.release-requested.v1",
    "euroflow.inventory.released.v1",
    "euroflow.shipment.created.v1",
    "euroflow.shipment.status-changed.v1",
    "euroflow.shipment.creation-failed.v1"
)

foreach ($topic in $topics) {

    foreach ($name in @($topic, "$topic.DLT")) {

        docker exec euroflow-kafka `
            /opt/kafka/bin/kafka-topics.sh `
            --bootstrap-server localhost:29092 `
            --create `
            --if-not-exists `
            --topic $name `
            --partitions 3 `
            --replication-factor 1

        if ($LASTEXITCODE -ne 0) {
            throw "Failed to create topic: $name"
        }
    }
}

docker exec euroflow-kafka `
    /opt/kafka/bin/kafka-topics.sh `
    --bootstrap-server localhost:29092 `
    --list

if ($LASTEXITCODE -ne 0) {
    throw "Topic verification failed"
}