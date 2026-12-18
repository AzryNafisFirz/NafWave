FROM node:22-alpine
WORKDIR /app
COPY package.json server.js backup.js ./
ENV DATA_DIR=/app/data PORT=8080
VOLUME /app/data
EXPOSE 8080
CMD ["node", "--no-warnings", "server.js"]
