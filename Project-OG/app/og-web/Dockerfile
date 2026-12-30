FROM nginxinc/nginx-unprivileged:mainline-alpine-slim@sha256:a8cb0f33d51fa107c96fd2bd3a71aaf564ec131e9d2bdf8700944f0ed8b170d7

# apk needs root, at build time only
USER root  

# The digest freezes the base image, so this adds the security fixes released since

RUN apk upgrade --no-cache

COPY nginx.conf security-headers.conf /etc/nginx/
# must match the root in nginx.conf, or every page returns 404
COPY index.html style.css app.js config.js /opt/og-web/
# back to non-root. Without :65532, the group would be root's
USER 65532:65532

EXPOSE 8080

# daemon off: nginx must stay in the foreground, or the container stops
ENTRYPOINT ["/usr/sbin/nginx", "-g", "daemon off;"]
