import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { federation } from "@module-federation/vite";
export default defineConfig({
  base: "/mfe/activity/",
  plugins: [
    react(),
    federation({
      name: "activity",
      filename: "remoteEntry.js",
      dts: false,
      exposes: { "./App": "./src/App.tsx" },
      shared: {
        react: { singleton: true, requiredVersion: "19.2.4" },
        "react-dom": { singleton: true, requiredVersion: "19.2.4" },
        "react-router-dom": { singleton: true, requiredVersion: "7.18.7" },
      },
    }),
  ],
  build: { target: "es2022" },
});
