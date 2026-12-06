import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

// In development the SPA runs on :5173 and everything server-side goes to the gateway on :8080.
// The Host header is kept (changeOrigin: false) so the gateway builds OAuth redirect URIs for :5173.
const gateway = { target: "http://localhost:8080", changeOrigin: false };

export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    rolldownOptions: {
      output: {
        // React and the router change rarely: their own chunk caches across app releases.
        codeSplitting: {
          groups: [{ name: "react", test: /node_modules[\\/](react|react-dom|react-router|scheduler)[\\/]/ }],
        },
      },
    },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      "/api": gateway,
      "/sse": gateway,
      "/oauth2": gateway,
      "/login/oauth2": gateway,
      "/logout": gateway,
    },
  },
});
