# syntax=docker/dockerfile:1

FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY event-contracts/pom.xml event-contracts/pom.xml
COPY order-service/pom.xml order-service/pom.xml
COPY inventory-service/pom.xml inventory-service/pom.xml
COPY shipment-service/pom.xml shipment-service/pom.xml

COPY event-contracts/src event-contracts/src
COPY shipment-service/src shipment-service/src

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -pl shipment-service -am clean package \
    -DskipTests

RUN set -eux; \
    mkdir -p /output; \
    cp shipment-service/target/shipment-service-*.jar /output/application.jar

FROM eclipse-temurin:21-jre-jammy AS runtime

LABEL org.opencontainers.image.title="EuroFlow shipment-service"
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

ENV SHIPMENT_SERVER_PORT=8084
ENV SHIPMENT_SERVER_ADDRESS=0.0.0.0

EXPOSE 8084

USER 10001:10001

STOPSIGNAL SIGTERM

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
