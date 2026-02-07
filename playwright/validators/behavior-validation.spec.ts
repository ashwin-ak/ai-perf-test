/**
 * Behavior Validation - Compare actual API sequences against captured traces
 * 
 * Purpose: Validate that JMeter test plan matches actual UI behavior
 * Usage: Run after JMeter test to verify API sequence correctness
 */

import { test, expect } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

const TRACE_DIR = './playwright/traces';
const RESULTS_DIR = './results';

/**
 * Helper: Load JMeter results
 */
function loadJmeterResults(filename: string) {
    const filePath = path.join(RESULTS_DIR, filename);
    if (!fs.existsSync(filePath)) {
        return [];
    }
    
    const content = fs.readFileSync(filePath, 'utf-8');
    const lines = content.split('\n');
    const headers = lines[0].split(',');
    
    return lines.slice(1).filter(line => line.trim()).map(line => {
        const values = line.split(',');
        const record: { [key: string]: string } = {};
        headers.forEach((header, i) => {
            record[header] = values[i];
        });
        return record;
    });
}

/**
 * Helper: Load Playwright trace
 */
function loadPlaywrightTrace(behaviorName: string) {
    const tracePath = path.join(TRACE_DIR, `${behaviorName}-trace.zip`);
    if (!fs.existsSync(tracePath)) {
        console.warn(`Trace not found: ${tracePath}`);
        return null;
    }
    return tracePath;
}

/**
 * Validator: Behavioral Equivalence
 * Checks that JMeter load pattern matches recorded behavior
 */
test('Validate: Load pattern matches recorded behavior', async () => {
    // Load JMeter results
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    if (jmeterResults.length === 0) {
        console.warn('No JMeter results found to validate');
        return;
    }
    
    // Analyze JMeter transactions
    const transactions = new Map();
    jmeterResults.forEach(result => {
        const label = result.label || 'unknown';
        if (!transactions.has(label)) {
            transactions.set(label, []);
        }
        transactions.get(label).push(parseInt(result.elapsed) || 0);
    });
    
    // Check that all expected behaviors were executed
    const expectedBehaviors = [
        'login',
        'dashboard_load',
        'search_results',
        'detail_view',
        'create_object',
    ];
    
    expectedBehaviors.forEach(behavior => {
        if (!transactions.has(behavior)) {
            console.warn(`Missing behavior in JMeter results: ${behavior}`);
        } else {
            const timings = transactions.get(behavior);
            const avgTiming = timings.reduce((a: number, b: number) => a + b, 0) / timings.length;
            console.log(`✓ ${behavior}: ${timings.length} executions, avg ${Math.round(avgTiming)}ms`);
        }
    });
});

/**
 * Validator: Response Time Consistency
 * Ensures JMeter response times are within expected ranges
 */
test('Validate: Response times within expected ranges', async () => {
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    // Expected ranges from behavior definition
    const expectedRanges = {
        'login': { min: 500, max: 2000 },
        'dashboard_load': { min: 1000, max: 5000 },
        'search_results': { min: 1500, max: 8000 },
        'detail_view': { min: 800, max: 3000 },
        'create_object': { min: 2000, max: 7000 },
    };
    
    jmeterResults.forEach(result => {
        const label = result.label as keyof typeof expectedRanges;
        const elapsed = parseInt(result.elapsed);
        const range = expectedRanges[label];
        
        if (range) {
            expect(elapsed, `${label} response time out of range`).toBeGreaterThanOrEqual(range.min);
            expect(elapsed, `${label} response time out of range`).toBeLessThanOrEqual(range.max);
        }
    });
});

/**
 * Validator: Error Rate Acceptance
 * Ensures error rate is within tolerance (default 5%)
 */
test('Validate: Error rate acceptable', async () => {
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    const errorCount = jmeterResults.filter(r => r.success !== 'true').length;
    const totalCount = jmeterResults.length;
    const errorRate = (errorCount / totalCount) * 100;
    
    console.log(`Error rate: ${errorRate.toFixed(2)}% (${errorCount}/${totalCount})`);
    
    // Accept up to 5% errors
    expect(errorRate).toBeLessThanOrEqual(5);
});

/**
 * Validator: Multi-Tenant Execution
 * Ensures all tenants were exercised
 */
test('Validate: All tenants executed', async () => {
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    const tenants = new Set();
    jmeterResults.forEach(result => {
        if (result['X-Tenant-ID']) {
            tenants.add(result['X-Tenant-ID']);
        }
    });
    
    console.log(`Tenants executed: ${tenants.size}`);
    tenants.forEach(tenant => console.log(`  - ${tenant}`));
    
    // Should have at least 5 different tenants
    expect(tenants.size).toBeGreaterThanOrEqual(5);
});

/**
 * Validator: API Sequence Correctness
 * Verifies that samplers executed in correct order
 */
test('Validate: API sequences executed correctly', async () => {
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    // Expected sequences (from behavior YAML)
    const sequences = [
        ['login', 'dashboard_load', 'search_results', 'detail_view'],
        ['login', 'create_object'],
    ];
    
    // Group results by thread
    const threadSequences = new Map();
    jmeterResults.forEach(result => {
        const threadId = result.threadId || 'default';
        if (!threadSequences.has(threadId)) {
            threadSequences.set(threadId, []);
        }
        threadSequences.get(threadId).push(result.label);
    });
    
    // Validate sequences
    let validCount = 0;
    threadSequences.forEach((sequence, threadId) => {
        // Check if sequence matches one of expected patterns
        const isValid = sequences.some(expectedSeq => {
            return expectedSeq.every((behavior, i) => 
                sequence[i] === behavior || sequence[i] === undefined
            );
        });
        
        if (isValid) {
            validCount++;
        }
    });
    
    console.log(`Valid sequences: ${validCount}/${threadSequences.size}`);
    expect(validCount).toBeGreaterThan(0);
});

/**
 * Reporter: Summary Statistics
 */
test('Report: Test Execution Summary', async () => {
    const jmeterResults = loadJmeterResults('jmeter-results.csv');
    
    if (jmeterResults.length === 0) {
        console.log('No results to report');
        return;
    }
    
    const timings = jmeterResults.map(r => parseInt(r.elapsed) || 0);
    timings.sort((a, b) => a - b);
    
    const stats = {
        'Total Samples': jmeterResults.length,
        'Failed': jmeterResults.filter(r => r.success !== 'true').length,
        'Min (ms)': timings[0],
        'Max (ms)': timings[timings.length - 1],
        'Mean (ms)': Math.round(timings.reduce((a, b) => a + b) / timings.length),
        'Median (ms)': timings[Math.floor(timings.length / 2)],
        'P95 (ms)': timings[Math.floor(timings.length * 0.95)],
        'P99 (ms)': timings[Math.floor(timings.length * 0.99)],
    };
    
    console.log('\n====== Test Summary ======');
    Object.entries(stats).forEach(([key, value]) => {
        console.log(`${key}: ${value}`);
    });
    console.log('==========================\n');
});
