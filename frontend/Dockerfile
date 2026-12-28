FROM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
ARG VITE_API_BASE_URL=/api/v1
ARG VITE_OIDC_ISSUER=http://localhost:8180/realms/amane
ARG VITE_OIDC_CLIENT_ID=amane-web
ARG VITE_OIDC_REDIRECT_URI=http://localhost:3000/auth/callback
ARG VITE_ENABLE_DEMO=false
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL} \
    VITE_OIDC_ISSUER=${VITE_OIDC_ISSUER} \
    VITE_OIDC_CLIENT_ID=${VITE_OIDC_CLIENT_ID} \
    VITE_OIDC_REDIRECT_URI=${VITE_OIDC_REDIRECT_URI} \
    VITE_ENABLE_DEMO=${VITE_ENABLE_DEMO}

RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
