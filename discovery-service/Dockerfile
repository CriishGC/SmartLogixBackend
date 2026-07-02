FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

COPY . .

RUN mvn -q -DskipTests -pl discovery-service -am clean package

FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /workspace/discovery-service/target/*.jar app.jar

EXPOSE 8761
ENTRYPOINT ["java", "-jar", "/app/app.jar"]