# syntax=docker/dockerfile:1
FROM node:24-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:17-jdk-jammy AS build

WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

COPY src/main/ src/main/
COPY --from=frontend /frontend/dist/ frontend/dist/

RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --user-group sapargo

WORKDIR /app

RUN mkdir -p /var/lib/sapargo/photos && chown -R sapargo:sapargo /var/lib/sapargo

COPY --from=build --chown=sapargo:sapargo /build/target/*.jar /app/app.jar

USER sapargo

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
