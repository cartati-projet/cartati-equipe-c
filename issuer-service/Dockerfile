# Image du service issuer-service (port 8084).
# Contexte de construction = la RACINE du dépôt (le pom parent s'y trouve) :
#   docker build -f issuer-service/Dockerfile -t issuer-service .
# (docker compose le fait pour vous : docker compose up -d --build)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Le pom parent d'abord, puis le code de CE service seulement : les autres services ne sont pas copiés,
# et une modification ailleurs n'invalide pas cette image.
COPY pom.xml ./pom.xml
COPY issuer-service/pom.xml issuer-service/pom.xml
COPY issuer-service/src issuer-service/src
# Le cache Maven évite de retélécharger les dépendances à chaque construction.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B -f issuer-service/pom.xml package -DskipTests \
    && cp issuer-service/target/*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
EXPOSE 8084
# La JVM respecte la limite mémoire du conteneur.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
