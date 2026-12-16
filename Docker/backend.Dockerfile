FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY Backend/ ./
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
COPY Story/content-yaml/*.yaml ./content/
COPY Story/map/Map.md /opt/textadventure/map/Map.md
ENV APP_WORLD_CONTENT_PATH=/app/content
ENV APP_MAP_CONTENT_PATH=/opt/textadventure/map/Map.md
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
