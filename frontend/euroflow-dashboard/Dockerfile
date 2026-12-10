# syntax=docker/dockerfile:1

FROM node:24-alpine AS build

WORKDIR /workspace

COPY package.json package-lock.json ./

RUN --mount=type=cache,target=/root/.npm \
    npm ci --no-audit --no-fund

COPY . .

RUN npm run build:production

RUN test -f dist/euroflow-dashboard/browser/index.html

FROM nginxinc/nginx-unprivileged:mainline-alpine AS runtime

LABEL org.opencontainers.image.title="EuroFlow Operations Dashboard"
LABEL org.opencontainers.image.description="Angular logistics operations dashboard"
LABEL org.opencontainers.image.vendor="EuroFlow"

USER root


RUN apk upgrade --no-cache

RUN rm -rf /usr/share/nginx/html/* \
    && rm -f /etc/nginx/conf.d/default.conf

COPY --from=build \
     --chown=101:101 \
     /workspace/dist/euroflow-dashboard/browser/ \
     /usr/share/nginx/html/

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf /etc/nginx/security-headers.conf

COPY --chmod=755 \
     docker/40-runtime-auth-config.sh \
     /docker-entrypoint.d/40-runtime-auth-config.sh

RUN mkdir -p /tmp/euroflow \
    && chown 101:101 /tmp/euroflow

USER 101:101

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1

STOPSIGNAL SIGQUIT

CMD ["nginx", "-g", "daemon off;"]
