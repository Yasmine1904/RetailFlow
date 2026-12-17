import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { federation } from "@module-federation/vite";
export default defineConfig({
  base: "/",
  plugins: [
    react(),
    federation({
      name: "shell",
      filename: "remoteEntry.js",
      dts: false,
      remotes: {
        tasks: {
          type: "module",
          name: "tasks",
          entry: "/mfe/tasks/remoteEntry.js",
        },
        activity: {
          type: "module",
          name: "activity",
          entry: "/mfe/activity/remoteEntry.js",
        },
      },
      shared: {
        react: { singleton: true, requiredVersion: "19.2.4" },
        "react-dom": { singleton: true, requiredVersion: "19.2.4" },
        "react-router-dom": { singleton: true, requiredVersion: "7.18.7" },
      },
    }),
  ],
  build: { target: "es2022" },
});
