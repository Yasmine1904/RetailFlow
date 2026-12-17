import { defineConfig } from "@playwright/test";
export default defineConfig({
  testDir: "./tests",
  workers: 1,
  timeout: 120000,
  expect: { timeout: 10000 },
  outputDir: "../../test-results/browser",
  reporter: [["list"]],
  use: {
    baseURL: "http://localhost:8080",
    channel: process.env.RETAILFLOW_BROWSER_CHANNEL || undefined,
    launchOptions: {
      chromiumSandbox: true,
      ignoreDefaultArgs: ['--enable-unsafe-swiftshader', '--disable-ipc-flooding-protection', '--unsafely-disable-devtools-self-xss-warnings'],
    },
  },
});
