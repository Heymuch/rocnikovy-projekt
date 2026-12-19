FROM docker.io/library/node:24-alpine AS build
WORKDIR /workspace

COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY . .
RUN npm run build

FROM docker.io/library/nginx:1.30-alpine

ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
RUN apk add --no-cache openssl
COPY generate-cert.sh /docker-entrypoint.d/40-generate-cert.sh
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /workspace/dist/web/browser /usr/share/nginx/html

EXPOSE 80 443
