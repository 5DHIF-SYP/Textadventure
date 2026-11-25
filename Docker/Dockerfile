FROM node:22 AS frontend
WORKDIR /app
COPY Frontend/package*.json ./
RUN npm ci
COPY Frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS backend
WORKDIR /app
COPY Backend/ ./
COPY --from=frontend /app/dist ./src/main/resources/static
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /app/target/*.jar app.jar
# Authoritative Story source copied explicitly; never a second YAML source under Backend/.
COPY Story/content-yaml/world.yaml Story/content-yaml/rooms.yaml ./content/
ENV APP_WORLD_CONTENT_PATH=/app/content
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
