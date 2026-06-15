# syntax=docker/dockerfile:1

# ---- Build stage ----
FROM node:22-alpine AS build
WORKDIR /app
# Reproducible installs from the lockfile.
COPY package.json package-lock.json* ./
RUN npm ci
COPY . .
RUN npm run build

# ---- Runtime stage (nginx) ----
FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

# wget ships with the BusyBox in nginx:alpine, so no extra packages needed.
HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=5 \
    CMD wget -q -O /dev/null http://localhost:80/healthz || exit 1

ARG VERSION=dev
ARG VCS_REF=local
LABEL org.opencontainers.image.title="atm-platform-frontend" \
      org.opencontainers.image.description="ATM banking platform - React SPA served by nginx" \
      org.opencontainers.image.source="https://github.com/NAVEENBANDI123/atm-platform1" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${VCS_REF}"

CMD ["nginx", "-g", "daemon off;"]
