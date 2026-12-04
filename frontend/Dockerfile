FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci --registry=https://registry.npmjs.org --replace-registry-host=always
COPY . .
RUN npm run build -- --configuration production

FROM nginx:1.27-alpine
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/elearning/browser/ /usr/share/nginx/html/
EXPOSE 80
