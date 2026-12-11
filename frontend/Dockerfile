# The frontend container: nginx serves the auth page and forwards API calls to the app.
# The page has one source of truth: onboarding-app/src/main/resources/static (Spring serves the same files on :8080).
# Build context is the repo root (see docker-compose.yml).
FROM nginx:1.27-alpine
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY onboarding-app/src/main/resources/static/ /usr/share/nginx/html/
EXPOSE 80
