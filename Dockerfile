
# BUILD FRONTEND
FROM node:22-alpine AS frontend-build

WORKDIR /frontend

COPY frontend/frontend/package*.json ./
RUN npm ci

COPY frontend/frontend/ ./
RUN npm run build


# BUILD BACKEND
FROM maven:3.9.9-eclipse-temurin-17 AS backend-build

WORKDIR /app

COPY pom.xml .
COPY src ./src

# Xóa giao diện cũ và thay bằng giao diện React
RUN rm -rf src/main/resources/static/*

COPY --from=frontend-build /frontend/dist/ ./src/main/resources/static/

RUN mvn clean package -DskipTests


# RUN APPLICATION
FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=backend-build /app/target/*.jar app.jar

EXPOSE 10000

ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT:-10000} -jar app.jar"]
