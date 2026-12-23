# Contenedor «apoyo» de la demo: directorio de prueba, buzón simulado y datos «(demo)» (sice-demo.jar --apoyo).
ARG BUILDER_IMAGE
ARG RUNTIME_IMAGE

FROM ${BUILDER_IMAGE} AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q clean package && cp target/sice-demo.jar /build/sice-demo.jar

FROM ${RUNTIME_IMAGE}
WORKDIR /apoyo
COPY --from=builder /build/sice-demo.jar /apoyo/sice-demo.jar
RUN mkdir -p /buzon && chmod 0777 /buzon && chmod 0444 /apoyo/sice-demo.jar
USER 1001:0
EXPOSE 3890 2525
ENTRYPOINT ["java", "-Xmx192m", "-Djava.awt.headless=true", "-jar", "/apoyo/sice-demo.jar", "--apoyo"]
