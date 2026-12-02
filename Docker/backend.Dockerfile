FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY Backend/ ./
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
COPY Story/content-yaml/world.yaml Story/content-yaml/rooms.yaml ./content/
ENV APP_WORLD_CONTENT_PATH=/app/content
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
