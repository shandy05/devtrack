FROM maven:3.10.2-eclipse-temurin-21-noble AS builder

WORKDIR /build

COPY pom.xml ./
COPY src/main ./src/main

RUN mvn -B -ntp -Dmaven.test.skip=true clean package

FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system devtrack \
    && useradd --system \
       --gid devtrack \
       --home-dir /app \
       --shell /usr/sbin/nologin \
       devtrack

COPY --from=builder \
    --chown=devtrack:devtrack \
    /build/target/backend-0.0.1-SNAPSHOT.jar \
    /app/app.jar

USER devtrack

EXPOSE 8083

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=6 \
    CMD curl --fail --silent --show-error \
    http://127.0.0.1:8083/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
