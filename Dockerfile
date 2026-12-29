# One image with everything: the backend also serves the pages, so there's one address and one service to run.

FROM node:22-alpine AS pages
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend ./
# Every visitor's browser gets this key, so it isn't a secret. Restrict it to your website's address at Google.
# The RailRadar key is a secret. It belongs only in the environment of the running service, never here.
ARG VITE_GOOGLE_MAPS_API_KEY=""
ARG VITE_GOOGLE_MAPS_MAP_ID="DEMO_MAP_ID"
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /app
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=pages /app/dist ./src/main/resources/static
# The tests run on GitHub before anything is merged.
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --create-home app
USER app
WORKDIR /home/app
COPY --from=server /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
