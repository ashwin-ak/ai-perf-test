/**
 * Playwright Test Configuration
 * 
 * This config runs Playwright tests in headless mode
 * Only used for behavior capture - NOT for load testing
 */

import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './playwright/behavior-capture',
  
  // Test timeout: 60 seconds (allow time for behavior capture)
  timeout: 60 * 1000,
  
  // Don't fail on network errors (flaky network)
  expect: {
    timeout: 5000,
  },
  
  // Global timeout: 5 minutes
  globalTimeout: 5 * 60 * 1000,
  
  // Run tests in parallel (but not too many to overload server)
  fullyParallel: false,
  workers: 1,  // Run sequentially to avoid race conditions
  
  // Retry policy
  retries: 1,
  
  reporter: [
    ['html', { open: 'never' }],
    ['json', { outputFile: 'playwright/results/results.json' }],
    ['list'],
  ],
  
  use: {
    // Base URL for navigation
    baseURL: process.env.APP_URL || 'https://staging.saas-platform.com',
    
    // Capture details
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
    trace: 'retain-on-failure',
    
    // Connection settings
    httpCredentials: {
      username: process.env.USERNAME || '',
      password: process.env.PASSWORD || '',
    },
    
    // Accept all cookies
    acceptDownloads: true,
    
    // Viewport for consistent captures
    viewport: { width: 1920, height: 1080 },
    
    // User agent to identify test traffic
    userAgent: 'BehaviorCapture/1.0 (Playwright)',
  },
  
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
  
  // NOTE: Removed webServer config - tests connect to existing staging/production environments
  // defined via APP_URL environment variable. No local server required.
});
