import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

// Builds straight into Spring Boot's static folder, so `mvnw spring-boot:run` serves the portal at http://localhost:8080
export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: { outDir: "../src/main/resources/static", emptyOutDir: true },
  server: { proxy: { "/api": "http://localhost:8080" } },
  test: { environment: "jsdom", setupFiles: ["./src/test/setup.ts"], globals: true },
});
