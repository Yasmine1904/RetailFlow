FROM node:22.12.0-alpine AS build
WORKDIR /app
COPY frontend/activity-mfe/package*.json ./
RUN npm ci
COPY frontend/activity-mfe/ ./
RUN npm run typecheck && npm run test && npm run build
FROM nginx:1.28.0-alpine
COPY frontend/activity-mfe/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
HEALTHCHECK --interval=20s --timeout=3s CMD wget -q -O /dev/null http://127.0.0.1/health || exit 1
