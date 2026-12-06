
# ==========================================
# 1. BUILD FRONTEND - React + Vite
# ==========================================
FROM node:22-alpine AS frontend-build

WORKDIR /frontend

COPY frontend/frontend/package*.json ./

RUN npm install

COPY frontend/frontend/ ./

RUN npm run build


# ==========================================
# 2. BUILD BACKEND - Spring Boot
# ==========================================
FROM maven:3.9.9-eclipse-temurin-17 AS backend-build

WORKDIR /app

COPY pom.xml .
COPY src ./src

# Đưa giao diện frontend vào Spring Boot
COPY --from=frontend-build /frontend/dist ./src/main/resources/static

RUN mvn clean package -DskipTests


# ==========================================
# 3. RUN APPLICATION
# ==========================================
FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=backend-build /app/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
