
# ==========================================
# DEVTRACK - BACKEND DOCKERFILE
# Java 21 + Spring Boot
# ==========================================

# STAGE 1: BUILD APPLICATION

FROM maven:3.10.2-eclipse-temurin-21-noble AS builder

WORKDIR /build

# Copy Maven configuration
COPY pom.xml ./

# Copy application sources
COPY src/main ./src/main

# Build the executable Spring Boot JAR.
# Automated tests already run separately in CI.
RUN mvn -B -ntp -Dmaven.test.skip=true clean package


# ==========================================
# STAGE 2: RUNTIME
# ==========================================

FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

# Run the application as a non-root user.
RUN groupadd --system devtrack \
    && useradd --system \
        --gid devtrack \
        --home-dir /app \
        --shell /usr/sbin/nologin \
        devtrack

# Copy only the built application.
COPY --from=builder \
    --chown=devtrack:devtrack \
    /build/target/backend-0.0.1-SNAPSHOT.jar \
    /app/app.jar

USER devtrack

EXPOSE 8083

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

