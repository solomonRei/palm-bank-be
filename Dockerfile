# syntax=docker/dockerfile:1
# One Dockerfile for every runnable module:
#   MODULE=jar                           -> monolith (palm-transactions.jar)
#   MODULE=services/iam-service          -> IAM
#   MODULE=services/es-portfolio-service -> EsPortfolio
#   MODULE=services/eligibility-service  -> EligibilityService
#   MODULE=services/alert-service        -> AlertService
ARG MODULE=jar

# ---------- build stage ----------
FROM maven:3.9.9-eclipse-temurin-17 AS build
ARG MODULE
WORKDIR /workspace

# Poms first, so dependency resolution is cached while sources change.
COPY pom.xml .
COPY common/pom.xml common/
COPY domain/pom.xml domain/
COPY persistence/pom.xml persistence/
COPY service/pom.xml service/
COPY api/pom.xml api/
COPY jar/pom.xml jar/
COPY messaging/pom.xml messaging/
COPY services/alert-service/pom.xml services/alert-service/
COPY services/iam-service/pom.xml services/iam-service/
COPY services/es-portfolio-service/pom.xml services/es-portfolio-service/
COPY services/eligibility-service/pom.xml services/eligibility-service/

COPY common/src common/src
COPY domain/src domain/src
COPY persistence/src persistence/src
COPY service/src service/src
COPY api/src api/src
COPY jar/src jar/src
COPY messaging/src messaging/src
COPY services/alert-service/src services/alert-service/src
COPY services/iam-service/src services/iam-service/src
COPY services/es-portfolio-service/src services/es-portfolio-service/src
COPY services/eligibility-service/src services/eligibility-service/src

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -DskipTests -pl "${MODULE}" -am package \
 && find "${MODULE}/target" -maxdepth 1 -name '*.jar' ! -name '*.original' -exec cp {} /workspace/app.jar \;

# ---------- runtime stage ----------
FROM eclipse-temurin:17-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app

ENV SPRING_PROFILES_ACTIVE=postgres \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
