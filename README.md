# COMPREHENSIVE README: Production-Ready Multi-Tenant Performance Testing

A complete performance testing solution for SaaS applications using:
- Apache JMeter for API load testing at scale
- Playwright for UI behavior discovery (not for load)
- YAML/CSV for behavior and tenant configuration
- Groovy/JSR223 for dynamic behavior-driven testing

============================================================================
TABLE OF CONTENTS
============================================================================

1. Architecture Overview
2. Quick Start
3. Behavior Discovery (Playwright)
4. Behavior Configuration (YAML)
5. Tenant Configuration
6. Running Tests (JMeter)
7. Multi-Tenant Execution
8. Think Time & Realism
9. Results & Reporting
10. Maintenance & Evolution
11. Production Deployment
12. Troubleshooting
13. Best Practices


============================================================================
1. ARCHITECTURE OVERVIEW
============================================================================

KEY PRINCIPLE: Separate concerns between behavior discovery and load testing

                   ┌─────────────────────────────────────┐
                   │  BEHAVIOR DISCOVERY (Playwright)     │
                   │  - One user flows through UI once    │
                   │  - Records API sequences & timings   │
                   │  - Captures parallel opportunities   │
                   │  Output: YAML behavior definitions   │
                   └────────────────x────────────────────┘
                                    │
                                    ▼
                   ┌─────────────────────────────────────┐
                   │  BEHAVIOR DEFINITIONS (YAML)         │
                   │  - API sequences per screen/action   │
                   │  - Sequential & parallel patterns    │
                   │  - Assertions & timeouts             │
                   │  - Think time profiles               │
                   └────────────────x────────────────────┘
                                    │
                                    ▼
                   ┌─────────────────────────────────────┐
                   │  SCALE TO LOAD (JMeter)              │
                   │  - Spin up 100+ virtual users        │
                   │  - Replay behaviors repeatedly       │
                   │  - Execute 30-100+ tenants           │
                   │ - Generate high-concurrency load     │
                   │  Output: Performance metrics          │
                   └──────────────────────────────────────┘

SEPARATION OF CONCERNS:
- Playwright: UI behavior (one real user at a time)
- JMeter: Load simulation (100s of concurrent users)
- YAML: Behavior versioning (UI changes tracked)
- Groovy: Dynamic behavior control (behavior ~= actual flow)


============================================================================
2. QUICK START
============================================================================

Prerequisites:
- Java 11+ (for JMeter)
- Node.js 14+ (for Playwright)
- Apache JMeter 5.6+
- SnakeYAML library for YAML parsing

Installation:
  # Install Playwright and dependencies
  npm install

  # Download JMeter plugins (if not included)
  # Ensure yaml-1.32.jar is in JMETER_HOME/lib/

  # Verify JMeter installation
  jmeter --version

Discover Behaviors (One-time):
  # Capture UI interactions and API sequences
  npm run capture-behaviors

  # Output will be in playwright/traces/ and printed to console
  # Copy YAML snippets to config/behaviors/v1/ui-behavior.yaml

Run a Quick Test:
  # Single tenant, 10 users, 5 minutes
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/jmeter-results.csv \
    -Jthreads=10 \
    -Jrampup=30 \
    -Jduration=300

View Results:
  # Generate HTML report (macOS/Linux)
  jmeter -g results/jmeter-results.csv \
    -o results/html-report/

  # Open in browser
  open results/html-report/index.html

Scale to 100 Users Across 5 Tenants:
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/load-test-results.csv \
    -Jthreads=100 \
    -Jrampup=60 \
    -Jduration=600 \
    -Jtenants.csv.file=config/tenants/tenants.csv


============================================================================
3. BEHAVIOR DISCOVERY (Playwright)
============================================================================

What is Behavior Capture?
- Run Playwright tests that execute real UI flows
- Intercept API calls and extract sequences
- Measure actual response times and payload sizes
- Identify which APIs can be parallelized
- Output as YAML for JMeter consumption

How it Works:
  1. Test script navigates through UI screen by screen
  2. Playwright intercepts all fetch/xhr requests
  3. Each API call is logged with method, URL, duration, size
  4. Related API calls grouped into behaviors (login, dashboard, etc.)
  5. YAML is generated with assertions and timeouts

Run Behavior Capture:
  # Discover all behaviors (against staging)
  npm run capture-behaviors \
    -- --grep "Capture"

  # Capture single behavior
  npx playwright test \
    -- --grep "Capture: Login"

Output:
  - Traces saved to: playwright/traces/
  - YAML printed to console (copy to config/behaviors/v1/ui-behavior.yaml)
  - Timing data used to set realistic timeouts

Example Output:
  ✓ Captured login: 2 API calls
    - name: "POST /api/v1/auth/login"
      payload_size_bytes: 256
      timeout_ms: 5000
      assertions:
        - field: "response.status"
          value: 200
        ...

Key Behaviors Captured:
  1. login - Authentication and session setup
  2. dashboard_load - Dashboard with parallel widgets
  3. search_results - Search query + parallel page loading
  4. detail_view - Object deep load (nested resources)
  5. create_object - Form submission and creation
  6. update_object - Fetch, modify, verify
  7. bulk_export - Long-running async operation with polling

Important Notes:
- Don't run Playwright against production (uses test data)
- Run against staging with realistic data
- Capture with realistic network conditions (not localhost)
- Update behaviors when UI/API flows change
- Version control behavior YAML files


============================================================================
4. BEHAVIOR CONFIGURATION (YAML)
============================================================================

File: config/behaviors/v1/ui-behavior.yaml

Structure:
  version: "1.0"
  behaviors:
    behavior_name:
      enabled: true/false
      description: "What this behavior does"
      type: "sequential|parallel|mixed"
      duration_ms_min: 500
      duration_ms_max: 5000
      api_sequence:
        - name: "METHOD /endpoint"
          payload_size_bytes: 256
          timeout_ms: 5000
          parallelGroup: "group_name" (optional)
          order: 1  (for mixed type)
          assertions:
            - field: "response.status"
              value: 200
          ...

Behavior Types:
  1. sequential - APIs executed one after another
  2. parallel - All APIs in group execute concurrently
  3. mixed - Sequential phases, some containing parallel APIs

    Example mixed (dashboard_load):
      Phase 1: GET /dashboard/metadata (sequential)
      Phase 2: [PARALLEL] GET /widgets/summary, analytics, alerts
      Phase 3: GET /user/preferences (sequential)

Execution in JMeter:
  - Sequential: Use Simple Controller with nested samplers
  - Parallel: Use Parallel Controller
  - Mixed: Sequential + Parallel Controllers nested

Versioning Behaviors:
  When UI changes:
    1. Create new version: config/behaviors/v2/
    2. Copy v1 to v2, make changes
    3. Update jmeter.properties: behavior.version=v2
    4. Run tests to validate
    5. Keep v1 for regression/historical comparison

Example Behavior (login):
  ```yaml
  login:
    enabled: true
    description: "User authentication and session setup"
    type: "sequential"
    duration_ms_min: 500
    duration_ms_max: 2000
    api_sequence:
      - name: "POST /api/v1/auth/login"
        payload_size_bytes: 256
        timeout_ms: 5000
        assertions:
          - field: "response.status"
            value: 200
          - field: "response.body.sessionId"
            exists: true
      - name: "GET /api/v1/auth/profile"
        payload_size_bytes: 0
        timeout_ms: 3000
        assertions:
          - field: "response.status"
            value: 200
  ```

Assertion Types Supported:
  - Status code: value, matches (regex)
  - Body fields: exists, equals, matches
  - Response time: less_than, greater_than
  - Content-type: equals

When to Update Behaviors:
  1. UI flow changes (new API calls)
  2. New API endpoints introduced
  3. Parallelization opportunities identified
  4. Timeout thresholds change
  5. API sequences reorder


============================================================================
5. TENANT CONFIGURATION
============================================================================

File: config/tenants/tenants.yaml (primary)
File: config/tenants/tenants.csv (for JMeter CSV loader)

Multi-Tenant Model:
  - Define 30-100+ tenants once
  - Each tenant has unique URL, auth, headers, data pool
  - Scale test by enabling different tenant subsets
  - No hardcoding of tenant-specific logic in JMeter

Tenant Properties:
  enabled: true/false - Include in test?
  tier: "enterprise|mid-market|smb" - Sizing tier
  region: "us-east-1|eu-west-1|..." - Geographic location
  baseUrl: "https://acme.saas-platform.com" - Tenant API endpoint
  authType: "oauth2|api-key|saml|basic" - Authentication mechanism
  headers: {...} - Tenant-specific headers
  dataPool: "acme-pool" - Test data set for this tenant
  isolationLevel: "strong|standard|weak" - Multi-tenancy model
  concurrencyLimit: 100 - Max concurrent users for this tenant

Example Tenant:
  ```yaml
  acme-corp:
    enabled: true
    tier: "enterprise"
    region: "us-east-1"
    baseUrl: "https://acme.saas-platform.com"
    authType: "oauth2"
    authEndpoint: "https://auth.acme.com/oauth/token"
    clientId: "${ACME_CLIENT_ID}"  # From environment vars
    clientSecret: "${ACME_CLIENT_SECRET}"
    scope: "api:read api:write"
    headers:
      X-Tenant-ID: "acme-corp-001"
      X-API-Version: "1.0"
    dataPool: "acme-corp-pool"
    isolationLevel: "strong"
    concurrencyLimit: 500
  ```

Environment Variables:
  ${TENANT_VAR_NAME} syntax in YAML
  Resolved at test startup from OS environment
  Use for secrets: API keys, passwords, OAuth credentials

Setting Secrets:
  # Linux/macOS
  export ACME_CLIENT_ID="your-client-id"
  export ACME_CLIENT_SECRET="your-client-secret"
  jmeter ...

  # Windows PowerShell
  $env:ACME_CLIENT_ID="your-client-id"
  jmeter ...

  # Or set in CI/CD (GitHub Actions, Jenkins, etc.)

Tenant CSV (for JMeter):
  Column format: tenant_name, enabled, user_type, load_weight, description
  
  Example row:
    acme-corp,true,mixed,40,"ACME Corporation - Enterprise"

  Load weight: Relative concurrent users (total normalized to 1.0)
                If acme-corp has weight 40, 5 others weight 10 each:
                Total = 40+10+10+10+10+10 = 90
                acme-corp gets 40/90 = 44.4% of total threads

Multi-Tenant Scaling:
  Development (8 tenants):
    jmeter -Jthreads=80 (10 per tenant)

  Staging (30 tenants):
    jmeter -Jthreads=300 (10 per tenant)

  Load Test (50 tenants):
    jmeter -Jthreads=500 (10 per tenant)

  Stress Test (100+ tenants):
    Use template: config/scaling.templateStart: 100-130
    Generate tenants via script:
      python3 scripts/generate-tenants.py --start 100 --end 130

Auth Type Details:

  oauth2:
    - OAuth2 token endpoint
    - Automatic token refresh
    - Multiple scopes support
    - Token cached in thread variables

  api-key:
    - Simple header-based auth
    - Key loaded from environment
    - Best for service accounts

  saml:
    - SAML metadata configuration
    - Metadata URL must be accessible
    - Token handling via assertions

  basic:
    - HTTP Basic Auth (base64 username:password)
    - Encoded automatically
    - For legacy systems


============================================================================
6. RUNNING TESTS (JMeter)
============================================================================

Test Plan File: jmeter/test-plans/Performance_Test_Plan.jmx
(Build this in JMeter GUI or use snippets in TEMPLATE_STRUCTURE.txt)

Basic Execution:
  jmeter -p jmeter.properties \
    -n \
    -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/jmeter-results.csv

Essential Parameters:
  -p <props_file>  Load properties file
  -n               Non-GUI mode (required for CI/CD)
  -t <test_file>   Test plan JMX file
  -l <results>     Output results CSV file
  -j <log_file>    Output log file
  -J <prop=val>    Override property (can repeat)

Common Overrides:
  -Jthreads=100           # Virtual users
  -Jrampup=60             # Seconds to reach target threads
  -Jduration=300          # Test duration in seconds
  -Jbehavior.version=v1   # Behavior version to use
  -Jtest.mode=load        # Test mode: smoke, load, stress

Test Modes:

  SMOKE TEST (Validation)
    Purpose: Verify test plan works, no load issues
    Config: jmeter -Jthreads=5 -Jrampup=10 -Jduration=60
    Result: Pass/fail, no performance metrics
    Duration: < 5 minutes

  LOAD TEST (Baseline)
    Purpose: Measure performance at expected production load
    Config: jmeter -Jthreads=100 -Jrampup=60 -Jduration=600
    Result: Response time, throughput, error rate
    Duration: 10-20 minutes

  STRESS TEST (Breaking point)
    Purpose: Find failure point, system breaking threshold
    Ramp-up: Gradual increase until errors spike
    Config: jmeter -Jthreads=500 -Jrampup=120 -Jduration=300
    Result: Max throughput, resource utilization graphs
    Duration: 20+ minutes

  ENDURANCE TEST (Stability)
    Purpose: Detect memory leaks, stability over time
    Config: jmeter -Jthreads=100 -Jrampup=60 -Jduration=3600
    Result: Performance degradation over time
    Duration: 1+ hour

Example Commands:

  # Smoke test
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/smoke-test.csv \
    -Jthreads=5 -Jrampup=10 -Jduration=60

  # Load test on 3 tenants
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/load-test.csv \
    -Jthreads=30 -Jrampup=60 -Jduration=600 \
    -Jtenants.csv.file=config/tenants/tenants-3-sample.csv

  # Stress test on all 50 tenants
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/stress-test.csv \
    -Jthreads=500 -Jrampup=120 -Jduration=600 \
    -Jtenants.csv.file=config/tenants/tenants-full.csv

  # Endurance test with detailed logging
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/endurance-test.csv \
    -Jthreads=100 -Jduration=3600 \
    -Jlog.level=DEBUG


============================================================================
7. MULTI-TENANT EXECUTION
============================================================================

Multi-Tenant Threading Model:

  Thread Model: One CSV row = One virtual user = One tenant
  
  Example: 30 tenants × 5 users each = 150 concurrent users
  
  Thread Group Configuration:
    - Threads: 150
    - Ramp-up: 60 seconds (2.5 users/second)
    - Duration: 600 seconds
    - CSV Data Set: tenants.csv with 30 rows
    - Loop: 1 (each thread processes one tenant row)

  Tenant Assignment:
    - Thread 1 → Row 1 (acme-corp)
    - Thread 2 → Row 2 (global-finance)
    - ...
    - Thread 30 → Row 30 (tenant-030)
    - Thread 31 → Row 1 (acme-corp) [wraps around]
    - ...

Tenant Isolation:

  Strong Isolation (Enterprise tenants):
    - Separate database
    - Separate auth realm
    - No cross-tenant data access
    - Example: acme-corp, global-finance

  Standard Isolation:
    - Shared database, tenant column filters
    - Separate auth realm
    - Fast data isolation
    - Example: techstart-inc, healthcare-plus

  Weak Isolation (SMB multi-tenant):
    - Shared everything, account-level separation
    - Shared auth realm
    - Minimum overhead
    - Example: startup-lab, consulting-group

Load Distribution by Tenant Tier:

  Distribution Weights (config/tenants/tenants.csv):

    acme-corp (enterprise):         40 users
    global-finance (enterprise):    30 users
    techstart-inc (mid-market):     20 users
    healthcare-plus (mid-market):   35 users
    marketing-pro (mid-market):     15 users
    [5 SMB tenants] × 5:            25 users
    ─────────────────────────────────────
    Total:                         165 users

  Calculation (with CSV load_weight column):
    - Each tenant has load_weight (relative units)
    - weights: 40, 30, 20, 35, 15, 5×5 = 165 total
    - If running 100 threads: acme-corp gets 40/165 × 100 = 24 threads

Handling Noisy Neighbors:

  Scenario 1: One tenant is slow
    Problem: Slow tenant delays other threads
    Solution: Isolation level, timeout configuration
    Monitor: Per-tenant response times

  Scenario 2: One tenant has burst traffic
    Problem: Spike in requests for single tenant
    Solution: Enable noisy neighbor testing
    Config: config/tenants/tenants.yaml → noisyNeighbors section

  Scenario 3: Cross-tenant contention
    Problem: Shared resource bottleneck
    Solution: Stagger tenant test start times
    Config: Add random delay before first request per thread

Per-Tenant Reporting:

  JMeter results include:
    - X-Tenant-ID header (per request)
    - Response time by tenant
    - Error rate by tenant
    - Throughput by tenant

  Analysis:
    # Extract metrics for single tenant
    grep "acme-corp" results/jmeter-results.csv | \
      awk -F, '{sum+=$6; count++} END {print "Avg: " sum/count "ms, Total: " count}'

    # Compare tenants
    for tenant in acme-corp global-finance techstart-inc; do
      avg=$(grep "$tenant" results/jmeter-results.csv | \
            awk -F, '{sum+=$6; count++} END {print sum/count}')
      echo "$tenant: $avg ms"
    done


============================================================================
8. THINK TIME & REALISM
============================================================================

Why Think Time Matters:
  - Real users pause between actions (reading, deciding)
  - JMeter without think time = unrealistic thundering herd
  - Different user types have different pacing
  - Think time profiles from production telemetry

Think Time Configuration:

  File: config/timers/think-time.yaml
  
  Profiles (by user type):
    - viewer: 3-4s between actions (reads carefully)
    - operator: 1.5-2.5s between actions (operational speed)
    - power_user: 0.3-1s (efficient, rapid-fire)
    - admin: 5-10s (reviews carefully)
    - peak_rush: 100-500ms (minimal think time)
    - off_peak: 5-10s (sparse activity)

  Timer Implementation:
    - Gaussian distribution (realistic variation)
    - Min/max bounds to prevent extremes
    - Per-behavior customization
    - Random seed for variety

JMeter Timer Setup:

  1. Add Gaussian Timer to each Transaction Controller
  2. Configure from think-time.yaml for that behavior/profile
  3. Element Name: "Think Time: <behavior_name>"
  4. Delay (milliseconds): ${mean}
  5. Deviation Percentage: ${stddev_percent}
  6. Connect Servers: False

Example Configuration (for login, viewer profile):

  Timer Element:
    Delay: 1500  (mean = 1500ms)
    Deviation: 500  (stddev = 500ms)
    Range: 500-3500ms

  JMeter Gaussian Timer:
    Requires: timer.gaussian_offset
    Formula: delay + (random ± stddev)
    Result: 70% of samples 1000-2000ms, 95% within 500-3500ms

Dynamic Think Time:

  Instead of hardcoded values:
    1. Load profile from YAML at test startup
    2. Get mean/stddev for behavior + user_type
    3. Calculate range (mean ± 2×stddev)
    4. Apply timer to sampler

  Achieved via:
    - JSR223 Preprocessor loads think-time.yaml
    - Extracts profile for current behavior
    - Sets variable: think_time_delay, think_time_stddev
    - Timer references: ${think_time_delay}, ${think_time_stddev}

Realistic Scenarios:

  Office Hours (9am-5pm):
    - Think time profile: "standard"
    - High concurrency, regular pattern
    - Expected load: 100-200 concurrent users

  Peak Hours (10-11am, 2-3pm):
    - Think time profile: "peak_rush"
    - Lower think time, higher concurrency
    - Expected load: 300-500 concurrent users

  Off-Peak (evenings, weekends):
    - Think time profile: "off_peak"
    - Higher think time, lower concurrency
    - Expected load: 10-50 concurrent users

  Mobile Users:
    - Higher think time (typing on mobile)
    - Custom profile: "mobile_user"
    - Lower throughput


============================================================================
9. RESULTS & REPORTING
============================================================================

Results Files:

  Primary output: results/jmeter-results.csv
  Format:
    timeStamp, elapsed, label, responseCode, responseMessage, threadName,
    dataType, success, failureMessage, bytes, sentBytes, grpThreads,
    allThreads, Latency, Connect

  Analysis files:
    - jmeter.log: Execution log with any errors
    - sample-results.jtl: Native JMeter format (more fields)
    - html-report/: Generated HTML dashboard

Key Metrics:

  1. Response Time (Apdex)
    - 95th percentile should be < 2s (user perceivable)
    - 99th percentile should be < 5s (outliers acceptable)
    - Measured per transaction (user journey)

  2. Throughput
    - Requests per second the system can handle
    - Should scale linearly with users up to breaking point
    - Measure by behavior (login, search, etc.)

  3. Error Rate
    - % of failed requests
    - Target: < 1% for normal load
    - Investigate spike in errors

  4. CPU/Memory Utilization
    - Monitor server-side during test
    - CPU should not saturate (headroom for traffic)
    - Memory should remain stable (no leaks)

  5. Resource Exhaustion
    - DB connections, thread pools, queue depth
    - Identify bottlenecks before breaking point
    - Tune for linear scaling

Generating Reports (Local):

  # Generate HTML report
  jmeter -g results/jmeter-results.csv \
    -o results/html-report/

  # Open in browser
  open results/html-report/index.html  # macOS
  start results/html-report/index.html # Windows
  xdg-open results/html-report/index.html # Linux

Reports Include:
  - Response time graphs (min, max, avg, percentiles)
  - Error rate timeline
  - Throughput over time
  - Transaction breakdown
  - Top slowest requests

Post-Test Analysis:

  # Extract statistics by behavior
  awk -F, '
    NR > 1 {
      behavior = $3
      elapsed = $2
      success = $9
      
      if (success == "true") {
        count[behavior]++
        sum[behavior] += elapsed
        if (min[behavior] == 0 || elapsed < min[behavior])
          min[behavior] = elapsed
        if (elapsed > max[behavior])
          max[behavior] = elapsed
      }
    }
    END {
      for (b in count) {
        avg = sum[b] / count[b]
        printf "%s: %d samples, avg=%dms, min=%dms, max=%dms\n",
               b, count[b], avg, min[b], max[b]
      }
    }
  ' results/jmeter-results.csv

  # Check error patterns
  grep ",false," results/jmeter-results.csv | \
    awk -F, '{print $3 ": " $10}' | sort | uniq -c

Validation Against Behavior Definitions:

  # Run Playwright validators after JMeter test
  npm run validate-behavior -- \
    --jmeter-results results/jmeter-results.csv

  Checks:
    1. All behaviors executed (from YAML)
    2. Response times within expected ranges
    3. Error rate acceptable (< 5%)
    4. All tenants participated
    5. API sequences correct


============================================================================
10. MAINTENANCE & EVOLUTION
============================================================================

When to Update Configuration:

  1. UI Changes
     - New screen added: Add behavior to YAML
     - Screen removed: Disable behavior in YAML
     - Flow reordered: Update api_sequence order
     - Parallel opportunity found: Add parallelGroup

  2. API Changes
     - New endpoint: Add to behavior, update sampler
     - Endpoint deprecated: Remove from behavior
     - Payload size increased: Update payload_size_bytes
     - Latency increased: Update timeout_ms

  3. Tenant Changes
     - New customer: Add to tenants.yaml
     - Region added: Create region-specific URL
     - Auth changed: Update authType, credentials
     - Scale changes: Adjust concurrencyLimit

  4. Performance Baseline Shift
     - Slower responses: Update think-time profile
     - User behavior changed: Adjust behavior weights
     - Peak load time shifted: Update behavior patterns

Versioning Strategy:

  Behavior Versions:
    config/behaviors/v1/  (current, in use)
    config/behaviors/v2/  (next, not yet active)
    config/behaviors/archive/v0.9.1/ (historical)

  When to bump version:
    - Major flow change (> 30% of APIs change)
    - New behaviors added
    - Parallel opportunities change
    - For regression testing against old behavior

  Activation:
    jmeter -Jbehavior.version=v2  # Switch versions

  Testing new version:
    # Run smoke test with new version
    jmeter -Jbehavior.version=v2 -Jthreads=5 ...
    
    # Validate results against Playwright
    npm run validate-behavior

  Rollback (if issues):
    # Revert to previous version
    jmeter -Jbehavior.version=v1 ...

Monitoring Test Plan Changes:

  Git workflow:
    git branch feature/ui-change
    # Update YAML behaviors
    # Test with smoke test
    git add config/behaviors/v2/
    git commit -m "Add v2 behaviors for new dashboard"
    # Create PR, peer review behavior changes
    # Merge when approved

  Review checklist:
    - [ ] API sequences match actual UI flow
    - [ ] Timeout values set realistically
    - [ ] Assertions cover critical validations
    - [ ] Parallelization opportunities identified
    - [ ] Think time profiles match user type
    - [ ] Tested against staging/dev environment

Keeping Tests in Sync:

  Weekly checklist:
    - [ ] Any new APIs not in behavior definition?
    - [ ] Are assertion success rates > 99%?
    - [ ] Response times stable vs last week?
    - [ ] Any new tenants to add?
    - [ ] Any deprecated tenant to disable?

  Monthly:
    - [ ] Run Playwright capture again (find changes)
    - [ ] Compare captured APIs vs test plan
    - [ ] Update timeouts based on recent trends
    - [ ] Review error logs, fix failures
    - [ ] Archive old results

  Quarterly:
    - [ ] Full system retesting (all behaviors, all tenants)
    - [ ] Create backup of working test plan
    - [ ] Plan next version (v2 → v3)
    - [ ] Brief team on learnings


============================================================================
11. PRODUCTION DEPLOYMENT
============================================================================

CI/CD Integration:

  GitHub Actions Example:
    ```yaml
    name: Performance Test
    on:
      schedule:
        - cron: '0 2 * * *'  # Daily at 2am
      workflow_dispatch:
    
    jobs:
      smoke-test:
        runs-on: ubuntu-latest
        steps:
          - uses: actions/checkout@v3
          
          - name: Set up Java
            uses: actions/setup-java@v3
            with:
              java-version: '11'
          
          - name: Download JMeter
            run: |
              wget https://archive.apache.org/dist/jmeter/...
              tar -xf apache-jmeter-5.6.tgz
              export PATH=$PATH:./apache-jmeter-5.6/bin
          
          - name: Run Smoke Test
            run: |
              jmeter -p jmeter.properties \
                -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
                -l results/smoke-test.csv \
                -Jthreads=10 -Jduration=300
            env:
              ACME_CLIENT_ID: ${{ secrets.ACME_CLIENT_ID }}
              ACME_CLIENT_SECRET: ${{ secrets.ACME_CLIENT_SECRET }}
          
          - name: Generate Report
            run: npm run generate-report
          
          - name: Upload Results
            uses: actions/upload-artifact@v3
            with:
              name: jmeter-results
              path: results/
    ```

  Jenkins Pipeline Example:
    ```groovy
    pipeline {
      agent any
      
      triggers {
        cron('H 2 * * *')
      }
      
      environment {
        JMETER_HOME = '/opt/jmeter'
        ACME_CLIENT_ID = credentials('acme-client-id')
        ACME_CLIENT_SECRET = credentials('acme-client-secret')
      }
      
      stages {
        stage('Run Smoke Test') {
          steps {
            sh '''
              cd $WORKSPACE
              $JMETER_HOME/bin/jmeter \
                -p jmeter.properties \
                -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
                -l results/smoke-test.csv \
                -Jthreads=10 -Jduration=300
            '''
          }
        }
        
        stage('Validate Results') {
          steps {
            sh 'npm run validate-behavior'
          }
        }
        
        stage('Report') {
          steps {
            publishHTML([
              reportDir: 'results/html-report',
              reportFiles: 'index.html',
              reportName: 'JMeter Report'
            ])
          }
        }
      }
      
      post {
        always {
          archiveArtifacts 'results/**'
        }
      }
    }
    ```

Docker Execution:

  # Build image with JMeter + test artifacts
  docker build -t perf-test:latest .

  # Run test in container
  docker run -it \
    -e ACME_CLIENT_ID \
    -e ACME_CLIENT_SECRET \
    -v $(pwd)/results:/app/results \
    perf-test:latest \
    jmeter -p jmeter.properties \
      -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
      -l results/jmeter-results.csv \
      -Jthreads=100 -Jduration=600

Kubernetes Distributed Load Testing:

  # Deploy JMeter controller + worker pods
  kubectl apply -f scripts/kubernetes/jmeter-controller.yaml
  kubectl apply -f scripts/kubernetes/jmeter-workers.yaml

  # Scale workers for higher load
  kubectl scale deployment jmeter-worker --replicas=10

  # Collect results from all pods
  kubectl exec jmeter-controller -- \
    jmeter.sh -g results/aggregate.csv

Scheduled Tests:

  Day/Time:       Peak load
  Daily 2am:      Smoke test (validation)
  Weekly Friday:  Full load test (baseline)
  Monthly:        Stress test (breaking point)

Alert Thresholds (automated):

  Red alerts:
    - Error rate > 5%
    - P99 response time > 5s
    - Throughput drops > 20%

  Yellow alerts:
    - Error rate > 1%
    - P95 response time > 2s
    - Any breaking/deprecated APIs used

  Post failure message to team:
    - Email on red alert
    - Slack notification on failure
    - Dashboard metric for trending


============================================================================
12. TROUBLESHOOTING
============================================================================

Common Issues:

  1. "Cannot load behavior YAML"
     Cause: File not found or YAML syntax error
     Solution:
       - Check behavior.version property matches directory
       - Validate YAML syntax: yamllint config/behaviors/v1/ui-behavior.yaml
       - Ensure file paths are relative to Test Plan directory

  2. "Tenant authentication fails"
     Cause: Bad credentials, expired token, wrong auth type
     Solution:
       - Verify credentials in environment: echo $ACME_CLIENT_ID
       - Check tenant config: grep "authType" config/tenants/tenants.yaml
       - Run single tenant smoke test: -Jtenants.csv.file=config/tenants/tenants-single.csv
       - Check error in jmeter.log: tail -f results/jmeter.log

  3. "Response assertion failures (high error rate)"
     Cause: API contract changed, assertion is wrong, API slow
     Solution:
       - Check behavior definition assertions match API
       -Increase timeout: Update timeout_ms in YAML
       - Verify API endpoint returns expected structure
       - Run Playwright capture to see what API actually returns

  4. "Tests hang/freeze"
     Cause: Deadlock, infinite loop, connection pool exhausted
     Solution:
       - Increase -Jthreads gradually (10→50→100)
       - Check while/for loops in test plan (max iterations)
       - Verify parallelGroup names are unique
       - Monitor JMeter thread count: jps -l | grep jmeter

  5. "Out of memory error"
     Cause: Too many threads, large responses, memory leak
     Solution:
       - Increase JMeter heap: export HEAP="-Xmx4g"
       - Reduce threads: -Jthreads=50
       - Disable detailed results: -Jdetailed.results=false
       - Clear old results files

  6. "Slow Playwright behavior capture"
     Cause: Network latency, missing waitFor, app slow
     Solution:
       - Capture against localhost/fast network
       - Ensure test account is pre-created
       - Increase Playwright timeout: timeout: 60000
       - Run single behavior: npx playwright test --grep "Login"

  7. "Inconsistent test results (flaky)"
     Cause: Race conditions, timing issues, external factors
     Solution:
       - Add explicit waits in Playwright: waitForLoadState('networkidle')
       - Increase think time multiplier: -Jthink.time.multiplier=1.5
       - Add retry for failed samplers
       - Fix assertion to be less strict

Debug Mode:

  # Enable debug logging
  jmeter -p jmeter.properties \
    -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
    -l results/debug-results.csv \
    -j results/debug.log \
    -Jlog.level=DEBUG \
    -Jlog.request.response=true \
    -Jthreads=5 -Jduration=60

  # Enable JMeter verbose mode
  export USER_CLASSPATH=/opt/jmeter/lib/ext/slf4j-api-1.7.5.jar
  jmeter ...

  # View thread dump (if hung)
  jps -l | grep jmeter  # Get PID
  jstack <PID> > thread-dump.txt
  grep -A 5 "waiting to lock" thread-dump.txt

Validation Checklist:

  Before running test:
    - [ ] JMeter installed and in PATH
    - [ ] YAML files validate (no syntax errors)
    - [ ] SnakeYAML library in classpath
    - [ ] Tenant credentials set in environment
    - [ ] Test file exists and is readable
    - [ ] Results directory exists and is writable
    - [ ] Behavior version property matches directory

  During test:
    - [ ] No errors in jmeter.log (first 50 lines)
    - [ ] Assertions passing (> 99% success)
    - [ ] Response times reasonable (< 5s)
    - [ ] CPU not maxed out on test machine
    - [ ] Network not saturated

  After test:
    - [ ] Results CSV has data (> 1000 lines)
    - [ ] HTML report generated
    - [ ] No error spikes in timeline graph
    - [ ] P95/P99 within SLA
    - [ ] Compared to baseline


============================================================================
13. BEST PRACTICES
============================================================================

Architecture:
  ✓ Keep behaviors in YAML, not in JMX
  ✓ One CSV row per virtual user (tenant)
  ✓ Use Parallel Controller (not hacks)
  ✓ Version control YAML and JMX files
  ✓ Test against staging, not production

Behavior Definition:
  ✓ Capture from real UI (Playwright)
  ✓ Include realistic assertions
  ✓ Set timeout from observed duration (1.5× mean)
  ✓ Identify parallel opportunities
  ✓ Document behavior in comments

Tenants:
  ✓ Define 30+ for realistic scale
  ✓ Mix tiers (enterprise, mid-market, SMB)
  ✓ Use environment variables for secrets
  ✓ Set concurrencyLimit per tenant
  ✓ Document isolation level assumptions

Think Time:
  ✓ Use Gaussian timers (not fixed delays)
  ✓ Set from production telemetry
  ✓ Different profiles for user types
  ✓ Add randomness to prevent synchronized load
  ✓ Document assumptions

Testing:
  ✓ Start with smoke tests (small scale)
  ✓ Gradually scale (10→100→1000 users)
  ✓ Run during off-peak hours (avoid prod impact)
  ✓ Monitor server-side metrics in parallel
  ✓ Compare against baseline

Maintenance:
  ✓ Run Playwright capture quarterly
  ✓ Update behaviors when UI changes
  ✓ Review error logs after each test
  ✓ Keep behavior versions for regression testing
  ✓ Document API contract changes

Reporting:
  ✓ Capture P95/P99 response times
  ✓ Report per-behavior metrics
  ✓ Include error breakdown
  ✓ Compare vs baseline/previous test
  ✓ Archive results for trending

Documentation:
  ✓ Keep README updated
  ✓ Document assumptions (URLs, auth, etc.)
  ✓ Explain behavior versioning strategy
  ✓ Provide runbook for common tests
  ✓ Troubleshooting guide for failures

============================================================================

For questions or issues, refer to:
- docs/TROUBLESHOOTING.md
- docs/API_BEHAVIOR_GUIDE.md
- docs/TENANT_SETUP.md
- docs/CI_CD_INTEGRATION.md

"""
