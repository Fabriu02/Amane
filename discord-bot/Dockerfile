# Stage 1: Build TypeScript ESM bundle (Node.js 22 LTS)
FROM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY tsconfig.json tsconfig.build.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

# Stage 2: Minimal non-root runtime image
FROM node:22-alpine AS runtime
WORKDIR /app
ENV NODE_ENV=production

RUN addgroup -S amane && adduser -S amane -G amane
COPY --from=build --chown=amane:amane /app/package.json ./package.json
COPY --from=build --chown=amane:amane /app/node_modules ./node_modules
COPY --from=build --chown=amane:amane /app/dist ./dist

USER amane
CMD ["node", "dist/index.js"]
