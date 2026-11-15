FROM maven:3.9.16-eclipse-temurin-21-alpine AS build

WORKDIR /workspace
COPY pom.xml mvnw ./
COPY .mvn ./.mvn
RUN chmod +x mvnw && ./mvnw -B -DskipTests dependency:go-offline

COPY src ./src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-noble AS runtime

WORKDIR /app
RUN groupadd --system --gid 10001 chargeshare \
    && useradd --system --uid 10001 --gid chargeshare --home-dir /nonexistent --shell /usr/sbin/nologin chargeshare
COPY --from=build --chown=chargeshare:chargeshare /workspace/target/chargeshare-api-0.0.1-SNAPSHOT.jar /app/chargeshare-api.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/chargeshare-api.jar"]
