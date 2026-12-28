FROM node:24-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /server
COPY server/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY server/src ./src
COPY --from=web /web/dist ./src/main/resources/static
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D app && mkdir /app && chown app /app
USER app
WORKDIR /app
COPY --from=server /server/target/localpulse.jar /tmp/
RUN java -Djarmode=tools -jar /tmp/localpulse.jar extract --destination /app
COPY start.sh ./
# Saves the loaded classes for the next start, which then needs about a third of the CPU time. There is no database
# here, so this run ends with an error on purpose. The file is written anyway, and the test makes sure of it.
RUN java -XX:ArchiveClassesAtExit=classes.jsa -Dspring.profiles.active=showcase \
      -Dlocalpulse.auth.jwt-secret=only-for-this-run-only-for-this-run -Dlocalpulse.auth.phone-pepper=only-for-this-run \
      -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none -Dspring.jpa.database=postgresql \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -jar localpulse.jar > /dev/null 2>&1; test -s classes.jsa
EXPOSE 8080
ENTRYPOINT ["sh", "start.sh"]
