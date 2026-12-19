FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

COPY pom.xml ./
COPY mobility-service/pom.xml mobility-service/
COPY context-service/pom.xml context-service/
COPY itinerary-ai-service/pom.xml itinerary-ai-service/
COPY api-gateway/pom.xml api-gateway/
RUN mvn -pl itinerary-ai-service -am dependency:go-offline -B --no-transfer-progress

COPY itinerary-ai-service/src itinerary-ai-service/src
RUN mvn -pl itinerary-ai-service -am package -DskipTests -B --no-transfer-progress

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=builder /workspace/itinerary-ai-service/target/*.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser
EXPOSE 8083

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -qO- http://localhost:8083/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
