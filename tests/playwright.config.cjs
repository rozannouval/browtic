const { defineConfig } = require('@playwright/test');
const { existsSync } = require('node:fs');
const path = require('node:path');

const edge = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
module.exports = defineConfig({
  testDir: __dirname,
  testMatch: 'contracts.spec.cjs',
  outputDir: path.join(__dirname, '../build/playwright'),
  reporter: 'list',
  forbidOnly: true,
  workers: 1,
  projects: [{ name: 'baseline' }, { name: 'target' }],
  use: {
    viewport: { width: 393, height: 820 },
    serviceWorkers: 'block',
    launchOptions: {
      executablePath: process.env.BROWSER_PATH || (existsSync(edge) ? edge : undefined),
    },
  },
});
