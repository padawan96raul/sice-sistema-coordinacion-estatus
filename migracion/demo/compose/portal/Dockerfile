# Portal de la demo: el mismo build de producción de guisice-portal, servido por nginx con el reenvío a los micros
# (en OpenShift lo hace la ruta). Las imágenes llegan por --build-arg desde .env.
ARG NODE_IMAGE
ARG NGINX_IMAGE

FROM ${NODE_IMAGE} AS builder
WORKDIR /app
COPY package.json package-lock.json ./
# El secreto «ca» es opcional: solo hace falta detrás de un proxy que inspecciona TLS.
RUN --mount=type=secret,id=ca,required=false \
    if [ -f /run/secrets/ca ]; then export NODE_EXTRA_CA_CERTS=/run/secrets/ca; fi; npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production --output-path=/dist && test -f /dist/browser/index.html

FROM ${NGINX_IMAGE}
COPY --from=compose nginx-demo.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /dist/browser /usr/share/nginx/html
EXPOSE 8080
