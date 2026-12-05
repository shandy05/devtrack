
# ==========================================
# DEVTRACK FRONTEND DOCKERFILE
# React + TypeScript + Vite + Nginx
# ==========================================

# STAGE 1: BUILD

FROM node:22-alpine AS builder

WORKDIR /app

# Install dependencies
COPY package.json package-lock.json ./

RUN npm ci

# Copy source files
COPY . .

# Production build
RUN npm run build


# ==========================================
# STAGE 2: NGINX
# ==========================================

FROM nginx:stable-alpine

# Remove default configuration
RUN rm /etc/nginx/conf.d/default.conf

# Copy custom Nginx configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Copy compiled React application
COPY --from=builder \
    /app/dist \
    /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]

