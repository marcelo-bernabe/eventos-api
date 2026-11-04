# ---------- Etapa 1: compilación ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---------- Etapa 2: imagen liviana de ejecución ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/eventos-api.jar app.jar
# El wallet de Oracle NO se copia en la imagen (sería público en Docker Hub):
# se monta como volumen en /app/wallet al ejecutar el contenedor.
ENV TNS_ADMIN=/app/wallet
# Punto de montaje del EFS (en la EC2: -v /mnt/efs/tickets:/app/efs)
ENV EFS_PATH=/app/efs
RUN mkdir -p /app/efs
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
