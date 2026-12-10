# syntax=docker/dockerfile:1

# --- Étape 1 : compilation (Maven + JDK 21) ----------------------------------------------------
FROM maven:3.10.0-eclipse-temurin-27 AS build

WORKDIR /workspace
COPY pom.xml ./
# Couche de dépendances mise en cache tant que le pom ne change pas.
RUN mvn -B -q dependency:resolve dependency:resolve-plugins > /dev/null
COPY src ./src
RUN mvn -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/application.jar extract --layers --destination target/extrait

# --- Étape 2 : exécution (JRE 21 seul, utilisateur non root) -----------------------------------
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL org.opencontainers.image.title="doc-assistant-rag-backend" \
      org.opencontainers.image.description="API d'assistant documentaire RAG : ingestion, pgvector, réponses sourcées" \
      org.opencontainers.image.source="https://github.com/michael-sibony/doc-assistant-rag" \
      org.opencontainers.image.licenses="MIT"

RUN addgroup -S -g 10001 app \
 && adduser -S -D -H -u 10001 -G app app

WORKDIR /app
COPY --from=build /workspace/target/extrait/dependencies/ ./
COPY --from=build /workspace/target/extrait/spring-boot-loader/ ./
COPY --from=build /workspace/target/extrait/snapshot-dependencies/ ./
COPY --from=build /workspace/target/extrait/application/ ./

USER 10001:10001
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=10 \
  CMD wget -qO /dev/null http://127.0.0.1:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "application.jar"]
