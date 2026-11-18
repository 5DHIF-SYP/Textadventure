# ---------- Stufe 1: Bauen ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Zuerst nur die pom.xml kopieren und Abhängigkeiten laden.
# Docker cached diesen Schritt, solange sich die pom.xml nicht ändert.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Dann den Quellcode kopieren und das JAR bauen.
# Tests laufen separat in der CI, deshalb hier übersprungen.
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---------- Stufe 2: Ausführen ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Nicht als root laufen
RUN addgroup -S app && adduser -S app -G app
USER app

COPY --from=build /app/target/app.jar app.jar

EXPOSE 8080

# Java nutzt höchstens 75 % des Container-Speichers
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
