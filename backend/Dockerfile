# syntax=docker/dockerfile:1

# ---- Build : compile le jar exécutable. Tests déjà exécutés en local/CI (mvn test) ;
# -DskipTests ici pour un build d'image reproductible et rapide, pas pour les éviter. ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
RUN mvn -B dependency:go-offline
COPY src ./src
COPY data-import ./data-import
RUN mvn -B package -DskipTests

# ---- Runtime : JRE seul (pas de Maven/JDK), utilisateur non-root ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S oliveconnect && adduser -S oliveconnect -G oliveconnect
WORKDIR /app
COPY --from=build --chown=oliveconnect:oliveconnect /app/target/olive-connect-api.jar ./app.jar
# Référentiel météo/maturité (III.2) : lu par DonneeExterneImportService depuis
# IMPORT_DATA_DIR (./data-import par défaut, relatif au répertoire de travail du process).
COPY --from=build --chown=oliveconnect:oliveconnect /app/data-import ./data-import
USER oliveconnect

# Render (et tout orchestrateur) injecte PORT ; application.yml le lit déjà
# (server.port: ${PORT:8083}, cf. docs/deployment/12-facteurs.md) — rien à faire ici.
EXPOSE 8083

# -XX:MaxRAMPercentage : la JVM doit respecter la limite mémoire du conteneur, pas celle
# de l'hôte (détectée par défaut dans un JRE moderne, mais explicite = pas de surprise sur
# un plan Render à mémoire restreinte).
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

# Pas de HEALTHCHECK Docker : Render interroge /actuator/health depuis l'extérieur
# (sous-sprint 5) — inutile d'installer curl/wget dans une image JRE minimale pour ça.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
