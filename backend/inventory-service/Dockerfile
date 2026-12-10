# syntax=docker/dockerfile:1

FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY config/ config/
COPY event-contracts/pom.xml event-contracts/pom.xml
COPY order-service/pom.xml order-service/pom.xml
COPY inventory-service/pom.xml inventory-service/pom.xml
COPY shipment-service/pom.xml shipment-service/pom.xml

COPY event-contracts/src event-contracts/src
COPY inventory-service/src inventory-service/src

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -pl inventory-service -am clean package \
    -DskipTests -Dquality.config.directory=${PWD}/config

RUN set -eux; \
    mkdir -p /output; \
    cp inventory-service/target/inventory-service-*.jar /output/application.jar

FROM alpine:3.22 AS telemetry-agent

ARG OTEL_JAVA_AGENT_VERSION=2.26.1

RUN apk add --no-cache curl ca-certificates \
    && mkdir -p /otel \
    && curl --fail --silent --show-error --location \
       --retry 3 \
       "https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar" \
       --output /otel/opentelemetry-javaagent.jar \
    && test -s /otel/opentelemetry-javaagent.jar

FROM eclipse-temurin:21-jre-jammy AS runtime

RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get clean \
    && rm -rf /var/lib/apt/lists/*

LABEL org.opencontainers.image.title="EuroFlow inventory-service"
LABEL org.opencontainers.image.description="EuroFlow Logistics Platform microservice"
LABEL org.opencontainers.image.vendor="EuroFlow"

RUN groupadd --system --gid 10001 euroflow \
    && useradd --system \
       --uid 10001 \
       --gid 10001 \
       --no-create-home \
       --shell /usr/sbin/nologin \
       euroflow

WORKDIR /app

COPY --from=build \
     --chown=10001:10001 \
     /output/application.jar \
     /app/application.jar

ENV SERVER_ADDRESS=0.0.0.0

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Duser.timezone=UTC"

ENV INVENTORY_SERVER_PORT=8083
ENV INVENTORY_SERVER_ADDRESS=0.0.0.0

EXPOSE 8083

COPY --from=telemetry-agent --chown=10001:10001 \
    /otel/opentelemetry-javaagent.jar \
    /opt/opentelemetry/opentelemetry-javaagent.jar

USER 10001:10001

STOPSIGNAL SIGTERM

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
