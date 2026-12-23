# Las imágenes se pueden sustituir por referencias aprobadas y fijadas por digest.
# tools/verificar-build.mjs --plan muestra el perfil compatible con package.json.
ARG NODE_IMAGE=image-registry.openshift-image-registry.svc:5000/openshift/nodejs:24
ARG NGINX_IMAGE=image-registry.openshift-image-registry.svc:5000/openshift/nginx-124:1-29

FROM ${NODE_IMAGE} AS builder
WORKDIR /app
USER root
COPY package.json package-lock.json ./
COPY tools/verificar-build.mjs tools/verificar-build.mjs
COPY config/imagenes-contenedor.json config/imagenes-contenedor.json
RUN node tools/verificar-build.mjs
RUN npm ci
COPY . .
RUN node tools/verificar-build.mjs
RUN npm run build -- --configuration production --output-path=/dist
RUN test -f /dist/browser/index.html

FROM ${NGINX_IMAGE} AS runtime
USER root
RUN mkdir -p /opt/app-root/src && rm -rf /opt/app-root/src/*
COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=builder /dist/browser /opt/app-root/src
RUN chmod -R a=rX /opt/app-root/src && chmod 644 /etc/nginx/nginx.conf
USER 1001:0
EXPOSE 8080
ENTRYPOINT ["nginx", "-g", "daemon off;"]
