# Documentation website: tables and diagrams are generated from the repository, Astro builds the site, nginx serves it.
FROM node:22-bookworm AS build
ARG TARGETARCH
ARG D2_VERSION=0.9.0
# version shown on the build pipeline page; the image has no Git history
ARG DOCS_VERSION=""
ENV DOCS_VERSION=${DOCS_VERSION}
RUN apt-get update \
 && apt-get install -y --no-install-recommends python3-yaml \
 && rm -rf /var/lib/apt/lists/* \
 && curl -fsSL "https://github.com/terrastruct/d2/releases/download/v${D2_VERSION}/d2-v${D2_VERSION}-linux-${TARGETARCH}.tar.gz" \
    | tar -xz -C /tmp \
 && install "/tmp/d2-v${D2_VERSION}/bin/d2" /usr/local/bin/d2 \
 && rm -rf /tmp/d2-*
WORKDIR /repo/docs
COPY docs/package.json docs/package-lock.json ./
RUN npm ci
WORKDIR /repo
COPY . .
WORKDIR /repo/docs
RUN npm run build

FROM nginx:alpine
COPY Docker/docs.nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /repo/docs/dist /usr/share/nginx/html
EXPOSE 80
