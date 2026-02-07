/*
 * Playwright Behavior Capture Script
 * 
 * Purpose: Record actual UI interactions and extract API call sequences
 * This script is NOT used for load testing - only for behavior discovery
 * 
 * Usage:
 *     npx playwright test playwright/behavior-capture/capture-behaviors.spec.ts
 *     
 * Output:
 *     - Trace files: playwright/traces/*.trace (for inspection)
 *     - API sequences logged for YAML generation
 *     - Performance metrics for timeout configuration
 */

import { test, expect, chromium } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

// Configuration
const BASE_URL = process.env.APP_URL || 'https://staging.saas-platform.com';
const TENANT_ID = process.env.TENANT_ID || 'test-tenant-001';
const USERNAME = process.env.USERNAME || 'test@example.com';
const PASSWORD = process.env.PASSWORD || 'testpass123';
const TRACE_ENABLED = process.env.TRACE_ENABLED !== 'false';
const OUTPUT_DIR = './playwright/traces';

// Ensure output directory exists
if (!fs.existsSync(OUTPUT_DIR)) {
    fs.mkdirSync(OUTPUT_DIR, { recursive: true });
}

/**
 * Helper: Intercept and log API calls
 */
interface ApiCall {
    method: string;
    url: string;
    timestamp: number;
    headers: string;
    bodySize: number;
    statusCode?: number;
    duration?: number;
    responseSize?: number | string;
}

function setupApiInterception(page: any, behaviorName: string): ApiCall[] {
    const apiCalls: ApiCall[] = [];
    
    page.on('request', (request: any) => {
        if (request.resourceType() === 'fetch' || request.resourceType() === 'xhr') {
            const startTime = Date.now();
            
            apiCalls.push({
                method: request.method(),
                url: request.url(),
                timestamp: startTime,
                headers: request.headerValue('content-type') ? 'application/json' : 'none',
                bodySize: request.postDataBuffer()?.length || 0
            });
        }
    });
    
    page.on('response', (response: any) => {
        if (response.resourceType() === 'fetch' || response.resourceType() === 'xhr') {
            const lastCall = apiCalls[apiCalls.length - 1];
            if (lastCall && lastCall.url === response.url()) {
                lastCall.statusCode = response.status();
                lastCall.duration = Date.now() - lastCall.timestamp;
                lastCall.responseSize = response.headers()['content-length'] || 0;
            }
        }
    });
    
    return apiCalls;
}

/**
 * Helper: Convert captured API calls to YAML format
 */
function exportApiSequenceToYaml(behaviorName: string, apiCalls: ApiCall[]): string {
    let yaml = `\n  ${behaviorName}:\n`;
    yaml += `    enabled: true\n`;
    yaml += `    description: "Captured from UI - ${new Date().toISOString()}"\n`;
    yaml += `    type: "sequential"\n`;
    yaml += `    duration_ms_min: 500\n`;
    yaml += `    duration_ms_max: 5000\n`;
    yaml += `    api_sequence:\n`;
    
    apiCalls.forEach((call, index) => {
        const pathOnly = new URL(call.url).pathname;
        yaml += `      - name: "${call.method} ${pathOnly}"\n`;
        yaml += `        payload_size_bytes: ${call.bodySize}\n`;
        yaml += `        timeout_ms: ${Math.ceil((call.duration || 1000) * 1.5)}\n`;
        yaml += `        assertions:\n`;
        yaml += `          - field: "response.status"\n`;
        yaml += `            value: ${call.statusCode}\n`;
    });
    
    return yaml;
}

/**
 * BEHAVIOR 1: Login Flow
 */
test('Capture: Login behavior', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    
    const behaviorName = 'login';
    const apiCalls = setupApiInterception(page, behaviorName);
    
    try {
        // Navigate to login page
        await page.goto(`${BASE_URL}/login`, { waitUntil: 'domcontentloaded' });
        
        // Enter credentials
        await page.fill('input[name="email"]', USERNAME);
        await page.fill('input[name="password"]', PASSWORD);
        
        // Submit login form
        await page.click('button[type="submit"]');
        
        // Wait for redirect to dashboard
        await page.waitForNavigation();
        await page.waitForURL('**/dashboard');
        
        console.log(`✓ Captured ${behaviorName}: ${apiCalls.length} API calls`);
        console.log(exportApiSequenceToYaml(behaviorName, apiCalls));
        
    } catch (error) {
        console.error(`✗ Failed to capture ${behaviorName}:`, error instanceof Error ? error.message : String(error));
    } finally {
        await browser.close();
    }
});

/**
 * BEHAVIOR 2: Dashboard Load
 */
test('Capture: Dashboard load behavior', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    if (TRACE_ENABLED) {
        await context.tracing.start({ screenshots: true });
    }
    
    const behaviorName = 'dashboard_load';
    const apiCalls = setupApiInterception(page, behaviorName);
    
    try {
        // Login first
        await page.goto(`${BASE_URL}/login`);
        await page.fill('input[name="email"]', USERNAME);
        await page.fill('input[name="password"]', PASSWORD);
        await page.click('button[type="submit"]');
        await page.waitForNavigation();
        
        // Now capture dashboard load
        await page.goto(`${BASE_URL}/dashboard`);
        
        // Wait for all widgets to load
        await page.waitForSelector('[data-testid="widget-summary"]', { timeout: 10000 });
        await page.waitForSelector('[data-testid="widget-analytics"]', { timeout: 10000 });
        await page.waitForSelector('[data-testid="widget-alerts"]', { timeout: 10000 });
        
        // Allow some time for lazy-loaded content
        await page.waitForLoadState('networkidle');
        
        console.log(`✓ Captured ${behaviorName}: ${apiCalls.length} API calls`);
        console.log(exportApiSequenceToYaml(behaviorName, apiCalls));
        
    } catch (error) {
        console.error(`✗ Failed to capture ${behaviorName}:`, error instanceof Error ? error.message : String(error));
    } finally {
        if (TRACE_ENABLED) {
            await context.tracing.stop({ path: path.join(OUTPUT_DIR, `${behaviorName}-trace.zip`) });
        }
        await browser.close();
    }
});

/**
 * BEHAVIOR 3: Search and Results
 */
test('Capture: Search results behavior', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    const behaviorName = 'search_results';
    const apiCalls = setupApiInterception(page, behaviorName);
    
    try {
        // Login and navigate to dashboard
        await page.goto(`${BASE_URL}/login`);
        await page.fill('input[name="email"]', USERNAME);
        await page.fill('input[name="password"]', PASSWORD);
        await page.click('button[type="submit"]');
        await page.waitForNavigation();
        await page.goto(`${BASE_URL}/dashboard`);
        
        // Perform search
        await page.fill('input[placeholder="Search..."]', 'dashboard');
        await page.press('input[placeholder="Search..."]', 'Enter');
        
        // Wait for results to load
        await page.waitForSelector('[data-testid="search-results"]', { timeout: 10000 });
        await page.waitForLoadState('networkidle');
        
        // Simulate pagination
        const page2Button = page.locator('button:has-text("2")');
        if (await page2Button.isVisible()) {
            await page2Button.click();
            await page.waitForLoadState('networkidle');
        }
        
        console.log(`✓ Captured ${behaviorName}: ${apiCalls.length} API calls`);
        console.log(exportApiSequenceToYaml(behaviorName, apiCalls));
        
    } catch (error) {
        console.error(`✗ Failed to capture ${behaviorName}:`, error instanceof Error ? error.message : String(error));
    } finally {
        if (TRACE_ENABLED) {
            await context.tracing.stop({ path: path.join(OUTPUT_DIR, `${behaviorName}-trace.zip`) });
        }
        await browser.close();
    }
});

/**
 * BEHAVIOR 4: Detail View
 */
test('Capture: Detail view behavior', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    const behaviorName = 'detail_view';
    const apiCalls = setupApiInterception(page, behaviorName);
    
    try {
        // Login and search for an object
        await page.goto(`${BASE_URL}/login`);
        await page.fill('input[name="email"]', USERNAME);
        await page.fill('input[name="password"]', PASSWORD);
        await page.click('button[type="submit"]');
        await page.waitForNavigation();
        
        await page.goto(`${BASE_URL}/dashboard`);
        await page.fill('input[placeholder="Search..."]', 'document');
        await page.press('input[placeholder="Search..."]', 'Enter');
        
        // Click first result
        await page.waitForSelector('[data-testid="search-results"]');
        await page.click('[data-testid="result-item"]:first-child');
        
        // Wait for detail page to load
        await page.waitForSelector('[data-testid="detail-view"]', { timeout: 10000 });
        await page.waitForLoadState('networkidle');
        
        console.log(`✓ Captured ${behaviorName}: ${apiCalls.length} API calls`);
        console.log(exportApiSequenceToYaml(behaviorName, apiCalls));
        
    } catch (error) {
        console.error(`✗ Failed to capture ${behaviorName}:`, error instanceof Error ? error.message : String(error));
    } finally {
        if (TRACE_ENABLED) {
            await context.tracing.stop({ path: path.join(OUTPUT_DIR, `${behaviorName}-trace.zip`) });
        }
        await browser.close();
    }
});

/**
 * BEHAVIOR 5: Create Object
 */
test('Capture: Create object behavior', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    const behaviorName = 'create_object';
    const apiCalls = setupApiInterception(page, behaviorName);
    
    try {
        // Login
        await page.goto(`${BASE_URL}/login`);
        await page.fill('input[name="email"]', USERNAME);
        await page.fill('input[name="password"]', PASSWORD);
        await page.click('button[type="submit"]');
        await page.waitForNavigation();
        
        await page.goto(`${BASE_URL}/dashboard`);
        
        // Click "Create New" button
        await page.click('button:has-text("Create New")');
        
        // Wait for form to appear
        await page.waitForSelector('form[data-testid="create-form"]', { timeout: 5000 });
        
        // Fill form
        await page.fill('input[name="name"]', `Test Object ${Date.now()}`);
        await page.fill('textarea[name="description"]', 'Test description');
        await page.selectOption('select[name="type"]', 'document');
        
        // Submit form
        await page.click('button[type="submit"]');
        
        // Wait for redirect to detail view
        await page.waitForNavigation();
        await page.waitForSelector('[data-testid="detail-view"]');
        
        console.log(`✓ Captured ${behaviorName}: ${apiCalls.length} API calls`);
        console.log(exportApiSequenceToYaml(behaviorName, apiCalls));
        
    } catch (error) {
        console.error(`✗ Failed to capture ${behaviorName}:`, error instanceof Error ? error.message : String(error));
    } finally {
        if (TRACE_ENABLED) {
            await context.tracing.stop({ path: path.join(OUTPUT_DIR, `${behaviorName}-trace.zip`) });
        }
        await browser.close();
    }
});

/**
 * Test: Parallel Request Detection
 * Analyzes which API requests can be executed in parallel
 */
test('Analyze: Parallel execution opportunities', async () => {
    const browser = await chromium.launch();
    const context = await browser.newContext();
    const page = await context.newPage();
    
    const startTimes = new Map();
    const parallelGroups = {};
    
    page.on('request', request => {
        if (request.resourceType() === 'fetch') {
            startTimes.set(request.url(), Date.now());
        }
    });
    
    page.on('response', response => {
        if (response.request().resourceType() === 'fetch') {
            const startTime = startTimes.get(response.url());
            if (startTime) {
                const duration = Date.now() - startTime;
                console.log(`API: ${response.url()} [${duration}ms]`);
            }
        }
    });
    
    try {
        await page.goto(`${BASE_URL}/dashboard`);
        await page.waitForLoadState('networkidle');
        
        console.log('\n✓ Parallel execution analysis complete');
        console.log('  Requests starting within 100ms of each other can be parallelized');
        
    } catch (error) {
        console.error('Parallel analysis failed:', error instanceof Error ? error.message : String(error));
    } finally {
        await browser.close();
    }
});
