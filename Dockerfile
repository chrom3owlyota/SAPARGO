FROM node:24-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:17-jdk-jammy AS build

WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN sed -i 's/\r$//' mvnw \
    && chmod +x mvnw \
    && ./mvnw -B -ntp -DskipTests dependency:go-offline

COPY src/ src/
RUN rm -rf src/main/resources/static
COPY --from=frontend /frontend/dist/ src/main/resources/static/

RUN ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --user-group sapargo

WORKDIR /app

COPY --from=build --chown=sapargo:sapargo /build/target/*.jar /app/app.jar

USER sapargo

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
