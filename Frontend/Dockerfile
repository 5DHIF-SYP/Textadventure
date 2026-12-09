# ---------- Stufe 1: Bauen ----------
FROM node:22-alpine AS build
WORKDIR /app

# Zuerst nur package.json + Lockfile, damit Docker die Abhängigkeiten cached
COPY package.json package-lock.json ./
RUN npm ci

# Dann den Quellcode kopieren und den Produktions-Build erstellen (dist/)
COPY . .
ARG VITE_APP_VERSION
RUN npm run build

# ---------- Stufe 2: Ausliefern ----------
FROM nginx:stable-alpine

# Das offizielle nginx-Image ersetzt beim Start ${...}-Variablen in
# /etc/nginx/templates/*.template und legt das Ergebnis in /etc/nginx/conf.d/ ab.
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html

# Wohin /api weitergeleitet wird (im Docker-Netz: Name des Backend-Containers)
ENV BACKEND_URL=http://backend:8080
# DNS-Server aus dem Container übernehmen (funktioniert in Docker und Kubernetes)
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1

EXPOSE 80
