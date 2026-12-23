# Imagen de un micro de SICE (el mismo Dockerfile en los cinco mssice-*). Build multietapa: Maven con las pruebas y el jar en una
# imagen solo de ejecución. Las dos imágenes base las aprueba Arquitectura (guía de despliegue, P-9): no traen valor por omisión,
# así que el build se detiene si faltan. Se pasan al construir:
#   --build-arg BUILDER_IMAGE=<imagen con JDK 21 y Maven 3.9>   --build-arg RUNTIME_IMAGE=<imagen con JRE o JDK 21>
# De preferencia fijadas por digest (@sha256:...). Ninguna credencial entra a la imagen: las pide el micro al correr
# (variables y Secret de OpenShift, sección 4 de la guía).
ARG BUILDER_IMAGE
ARG RUNTIME_IMAGE

FROM ${BUILDER_IMAGE} AS builder
USER root
WORKDIR /build
# Primero el pom, para que las dependencias queden en una capa propia mientras no cambie.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Las pruebas corren aquí y no se omiten: si una falla, no hay imagen.
RUN mvn -B -q clean package && cp target/*.jar /build/app.jar

FROM ${RUNTIME_IMAGE} AS runtime
USER root
WORKDIR /deployments
COPY --from=builder /build/app.jar /deployments/app.jar
# OpenShift corre con un UID arbitrario del grupo 0: el jar solo necesita leerse.
RUN chmod 0444 /deployments/app.jar && chgrp -R 0 /deployments && chmod g=u /deployments
# PORT es el que lee application.yaml (sin valor por omisión en el código); el ConfigMap puede cambiarlo.
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
USER 1001:0
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /deployments/app.jar"]
