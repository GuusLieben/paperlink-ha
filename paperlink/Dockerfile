FROM maven:3.9.11-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B verify

FROM eclipse-temurin:25-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends jq nginx \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/target/paperlink-rcp-java-0.6.0.jar /app/paperlink.jar
COPY ha/run.sh ha/options.sh ha/nginx.conf /app/ha/
RUN chmod +x /app/ha/run.sh
ENV OEPL_DB=/data/oepl.db OEPL_HTTP_HOST=0.0.0.0 OEPL_HTTP_PORT=8000
VOLUME ["/data"]
EXPOSE 8000 8099
ENTRYPOINT ["/app/ha/run.sh"]
