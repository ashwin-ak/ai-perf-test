# ARCHITECTURE DIAGRAMS

## 1. Overall System Architecture

```
┌─────────────────────────────────────────────────────────────────────┐
│                     PERFORMANCE TESTING PLATFORM                     │
└─────────────────────────────────────────────────────────────────────┘

┌──────────────────────┐
│   UI LAYER (Chrome)  │
│   Real User Session  │
│   - Click            │
│   - Type             │
│   - Submit           │
└──────────────────────┘
          ↓
┌──────────────────────────────────────────────────────────────────────┐
│         BEHAVIOR DISCOVERY (Playwright)                              │
│ - Intercept API calls                                                │
│ - Measure response times                                             │
│ - Track payload sizes                                                │
│ - Identify parallel opportunities                                    │
│ - Generate YAML output                                               │
└──────────────────────────────────────────────────────────────────────┘
          ↓
┌──────────────────────────────────────────────────────────────────────┐
│         BEHAVIOR DEFINITIONS (YAML)                                  │
│ - API sequences per screen/action                                    │
│ - Sequential & parallel patterns                                     │
│ - Realistic timeouts from observation                                │
│ - Assertions covering critical paths                                 │
│ - Version controlled (v1, v2, v3...)                                 │
└──────────────────────────────────────────────────────────────────────┘
          ↓
┌──────────────────────────────────────────────────────────────────────┐
│         LOAD GENERATION (JMeter)                                     │
│ - Spin up 100+ virtual users                                         │
│ - Replay behaviors repeatedly                                        │
│ - Execute 30-100+ tenants in parallel                                │
│ - Mix sequential + parallel API calls                                │
│ - Add realistic think time (Gaussian)                                │
│ - Multi-tenant isolation & auth                                      │
└──────────────────────────────────────────────────────────────────────┘
          ↓
┌──────────────────────────────────────────────────────────────────────┐
│         PRODUCTION SYSTEM UNDER TEST                                 │
│ - Subject to 100-1000 concurrent API requests                        │
│ - 30-100+ tenants making requests                                    │
│ - Mixed user types (viewer, operator, admin)                         │
│ - Realistic network patterns                                         │
└──────────────────────────────────────────────────────────────────────┘
          ↓ HTTP/REST API calls
┌──────────────────────────────────────────────────────────────────────┐
│         PERFORMANCE METRICS                                          │
│ - Transaction-level timings (user-perceivable)                       │
│ - Per-behavior response time breakdown                               │
│ - Per-tenant resource utilization                                    │
│ - Error rates and failure patterns                                   │
│ - Throughput and scalability trends                                  │
└──────────────────────────────────────────────────────────────────────┘
```

Key Principle:
- **Behavior Discovery** (Real users, small scale)
  ≠ 
- **Load Generation** (Synthetic users, large scale)

---

## 2. Multi-Tenant Load Distribution

```
Total Test Load: 100 Concurrent Users
Spread Across: 5 Tenants
Execution: All parallel with proper isolation

┌─────────────────────────────────────────────────────────────┐
│                 THREAD GROUP (100 threads)                  │
├─────────────────────────────────────────────────────────────┤
│
│  CSV Data Set: tenants.csv (5 rows)
│  ├─ Thread 1-20  → acme-corp       (weight: 40)
│  ├─ Thread 21-35 → global-finance  (weight: 30)
│  ├─ Thread 36-50 → techstart-inc   (weight: 20)
│  ├─ Thread 51-80 → healthcare+     (weight: 35)
│  └─ Thread 81-100→ marketing-pro   (weight: 15)
│
│  Each thread:
│  1. Load tenant config from CSV
│  2. Initialize auth (OAuth2/API key/etc)
│  3. Execute behavior sequence
│  4. Repeat with think time
│
└─────────────────────────────────────────────────────────────┘

Example: acme-corp (40 concurrent users doing):
┌──────────────────────────────────────────────────────────┐
│ BEHAVIOR SEQUENCE (per virtual user)                     │
├──────────────────────────────────────────────────────────┤
│                                                          │
│ 1. LOGIN (sequential)                                   │
│    ├─ POST /auth/login                                  │
│    ├─ GET /auth/profile                                 │
│    └─ Think time: 1500ms ± 500ms                        │
│                                                          │
│ 2. DASHBOARD LOAD (mixed)                               │
│    ├─ GET /dashboard/metadata                           │
│    ├─ [PARALLEL]                                        │
│    │  ├─ GET /widgets/summary                           │
│    │  ├─ GET /widgets/analytics                         │
│    │  └─ GET /widgets/alerts                            │
│    ├─ GET /user/preferences                             │
│    └─ Think time: 3000ms ± 1200ms                       │
│                                                          │
│ 3. SEARCH RESULTS (parallel pages)                      │
│    ├─ POST /search/query                                │
│    ├─ [PARALLEL]                                        │
│    │  ├─ GET /results?page=1                            │
│    │  └─ GET /results?page=2                            │
│    └─ Think time: 2500ms ± 1000ms                       │
│                                                          │
│ ... repeat for test duration ...                        │
│                                                          │
└──────────────────────────────────────────────────────────┘
```

---

## 3. Behavior Flow Example: Dashboard Load

```
UI Action: User clicks "Dashboard"
           ↓
Real behavior captured by Playwright:
  Duration: 2-5 seconds total
  
  ┌─────────────────────────────────────┐
  │ SEQUENTIAL PHASE 1                  │
  │ Fetch dashboard metadata            │
  ├─────────────────────────────────────┤
  │ GET /api/v1/dashboard/metadata      │
  │ Response time: 200ms                │
  │ Payload: 500 bytes                  │
  │ Status: 200                         │
  └─────────────────────────────────────┘
                  ↓
  ┌─────────────────────────────────────┐
  │ PARALLEL PHASE 2 (all start together)│
  ├─────────────────────────────────────┤
  │
  │  GET /dashboard/widgets/summary
  │  │ Response: 400ms
  │  │ Payload: 2KB
  │  │
  │  GET /dashboard/widgets/analytics
  │  │ Response: 600ms (slower)
  │  │ Payload: 5KB
  │  │
  │  GET /dashboard/widgets/alerts
  │    Response: 300ms
  │    Payload: 1KB
  │
  │  Total phase time: MAX(400, 600, 300)
  │                 = 600ms (wait for slowest)
  │
  └─────────────────────────────────────┘
                  ↓
  ┌─────────────────────────────────────┐
  │ SEQUENTIAL PHASE 3                  │
  │ Load user preferences               │
  ├─────────────────────────────────────┤
  │ GET /api/v1/user/preferences        │
  │ Response time: 150ms                │
  │ Payload: 300 bytes                  │
  │ Status: 200                         │
  └─────────────────────────────────────┘

BEHAVIOR DEFINITION (YAML):
  dashboard_load:
    type: "mixed"
    duration_ms_min: 1000
    duration_ms_max: 5000
    api_sequence:
      - name: "GET /api/v1/dashboard/metadata"
        parallelGroup: null        # Sequential
        order: 1
        timeout_ms: 5000
      
      - name: "GET /api/v1/dashboard/widgets/summary"
        parallelGroup: "widgets"   # Parallel group
        order: 2
        timeout_ms: 5000
      
      - name: "GET /api/v1/dashboard/widgets/analytics"
        parallelGroup: "widgets"   # Same group = concurrent
        order: 2
        timeout_ms: 5000
      
      - name: "GET /api/v1/dashboard/widgets/alerts"
        parallelGroup: "widgets"   # Same group = concurrent
        order: 2
        timeout_ms: 5000
      
      - name: "GET /api/v1/user/preferences"
        parallelGroup: null        # Sequential again
        order: 3
        timeout_ms: 5000

JMETER REPRESENTATION:
  
  Transaction Controller: dashboard_load
  ├─ Simple Controller: Phase 1
  │  └─ HTTP Sampler: GET /dashboard/metadata
  ├─ Parallel Controller: Phase 2
  │  ├─ HTTP Sampler: GET /widgets/summary
  │  ├─ HTTP Sampler: GET /widgets/analytics
  │  └─ HTTP Sampler: GET /widgets/alerts
  ├─ Simple Controller: Phase 3
  │  └─ HTTP Sampler: GET /user/preferences
  └─ Timer: Think time (3000ms ± 1200ms)
```

---

## 4. Dynamic Behavior Control Flow

```
┌────────────────────────────────────────────────────────┐
│ TEST PLAN STARTUP                                      │
├────────────────────────────────────────────────────────┤
│
│  JSR223 Preprocessor: BehaviorLoader.groovy
│  ├─ Load config/behaviors/v1/ui-behavior.yaml
│  ├─ Cache all behavior definitions in props
│  └─ Make available to all samplers
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ PER-THREAD SETUP (each virtual user)                   │
├────────────────────────────────────────────────────────┤
│
│  CSV Data Set Config → tenant_name (from CSV row)
│
│  JSR223 Preprocessor: TenantContextInit.groovy
│  ├─ Load tenant config from tenants.yaml
│  ├─ Initialize auth (OAuth2/API key)
│  ├─ Set headers (X-Tenant-ID, etc)
│  └─ Store in thread variables
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ PER-SAMPLER CONTROL (before each request)              │
├────────────────────────────────────────────────────────┤
│
│  JSR223 Preprocessor: DynamicSamplerControl.groovy
│  ├─ Get current_behavior from thread context
│  ├─ Load API sequence from cached behavior def
│  ├─ Check if THIS sampler is in the sequence
│  ├─ Decide ENABLE or SKIP
│  ├─ Get timeout, assertions, payload size
│  └─ Return decision to JMeter
│
│  If ENABLE:
│    ├─ Set HTTP timeout (from behavior def)
│    ├─ Add response assertions (from behavior def)
│    └─ Execute sampler
│  
│  If SKIP:
│    └─ Sampler skipped (doesn't count as failure)
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ SAMPLER EXECUTION (HTTP request)                       │
├────────────────────────────────────────────────────────┤
│
│  HTTP Sampler
│  ├─ Server: ${tenant_base_url}
│  ├─ Path: ${sampler_path}
│  ├─ Headers:
│  │  ├─ X-Tenant-ID: ${header_X-Tenant-ID}
│  │  ├─ Authorization: Bearer ${oauth2_token}
│  │  └─ ... (more headers)
│  ├─ Request Body (if POST/PUT)
│  └─ Timeout: ${behavior_timeout_ms}
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ RESPONSE VALIDATION (assertions)                       │
├────────────────────────────────────────────────────────┤
│
│  Response Assertions (from behavior def)
│  ├─ Status Code == 200
│  ├─ Body contains "sessionId"
│  ├─ Response time < timeout
│  └─ Content-Type == application/json
│
│  All assertions pass? → SUCCESS
│  Any assertion fails? → FAILURE (logged)
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ POST-SAMPLER PROCESSING                                │
├────────────────────────────────────────────────────────┤
│
│  JSR223 Postprocessor (behavior-specific)
│  ├─ Extract data from response
│  │  ├─ sessionId → stored in ${session_id}
│  │  ├─ objectId → stored in ${object_id}
│  │  └─ exportId → stored in ${export_id}
│  │
│  └─ Collect metrics
│     ├─ Response time
│     ├─ Payload size
│     └─ Tenant ID
│
└────────────────────────────────────────────────────────┘
                        ↓
┌────────────────────────────────────────────────────────┐
│ THINK TIME (between behaviors)                         │
├────────────────────────────────────────────────────────┤
│
│  Timer: Gaussian Timer
│  ├─ Load think-time profile from YAML
│  ├─ Get mean/stddev for behavior + user type
│  ├─ Calculate: delay ± random × stddev
│  └─ Sleep for calculated duration
│
└────────────────────────────────────────────────────────┘
                        ↓
         (Repeat: Next Behavior ...)
```

---

## 5. Tenant Authentication Flow

```
┌──────────────────────────────────────────────────────────┐
│ TENANT CONFIG (tenants.yaml)                             │
├──────────────────────────────────────────────────────────┤
│
│ acme-corp:
│   authType: "oauth2"
│   authEndpoint: "https://auth.acme.com/oauth/token"
│   clientId: ${ACME_CLIENT_ID}          ← From environment
│   clientSecret: ${ACME_CLIENT_SECRET}  ← From environment
│   scope: "api:read api:write"
│
└──────────────────────────────────────────────────────────┘
                        ↓
┌──────────────────────────────────────────────────────────┐
│ TENANT CONTEXT INITIALIZATION                           │
│ (TenantContextInit.groovy)                              │
├──────────────────────────────────────────────────────────┤
│
│ 1. Resolve environment variables:
│    ACME_CLIENT_ID = "abc123"
│    ACME_CLIENT_SECRET = "secret456"
│
│ 2. Call OAuth2 token endpoint:
│    POST https://auth.acme.com/oauth/token
│    {
│      "client_id": "abc123",
│      "client_secret": "secret456",
│      "grant_type": "client_credentials",
│      "scope": "api:read api:write"
│    }
│
│ 3. Response:
│    {
│      "access_token": "eyJhbGc...",
│      "token_type": "Bearer",
│      "expires_in": 3600
│    }
│
│ 4. Store in thread variables:
│    ${oauth2_token} = "eyJhbGc..."
│    ${oauth2_token_type} = "Bearer"
│    ${oauth2_token_expiry} = 1707494400
│
└──────────────────────────────────────────────────────────┘
                        ↓
┌──────────────────────────────────────────────────────────┐
│ API REQUEST (with auth)                                 │
├──────────────────────────────────────────────────────────┤
│
│ GET /api/v1/dashboard/metadata
│
│ Headers:
│   Authorization: Bearer eyJhbGc...  ← From ${oauth2_token}
│   X-Tenant-ID: acme-corp-001        ← From tenant config
│   X-API-Version: 1.0                ← From tenant config
│   User-Agent: PerfTest/1.0           ← From tenant config
│
│ Server: https://acme.saas-platform.com ← From tenant baseUrl
│
└──────────────────────────────────────────────────────────┘
```

---

## 6. CI/CD Integration Pipeline

```
┌────────────────────────────────────────────────────────┐
│ CRON TRIGGER                                           │
│ Daily 2 AM UTC                                         │
└────────────────────────────────────────────────────────┘
             ↓
┌────────────────────────────────────────────────────────┐
│ CI/CD SYSTEM (GitHub Actions / Jenkins / GitLab)      │
├────────────────────────────────────────────────────────┤
│
│ Stage 1: PREPARE
│ ├─ Checkout code
│ ├─ Download JMeter & dependencies
│ └─ Install SnakeYAML library
│
│ Stage 2: VALIDATE
│ ├─ Check YAML syntax
│ ├─ Verify CSV format
│ └─ Validate tenant configs
│
│ Stage 3: RUN TEST
│ ├─ Set environment (credentials)
│ ├─ Execute: ./run-performance-test.sh smoke
│ │  ├─ 10 users
│ │  ├─ 30s ramp-up
│ │  └─ 300s duration
│ └─ Capture results → results/smoke_*/jmeter-results.csv
│
│ Stage 4: ANALYZE
│ ├─ Extract metrics
│ ├─ Compare vs baseline
│ ├─ Check thresholds:
│ │  ├─ Error rate < 1%? ✓
│ │  ├─ P95 < 2s? ✓
│ │  └─ All behaviors executed? ✓
│ └─ PASS/FAIL decision
│
│ Stage 5: REPORT
│ ├─ Generate HTML report
│ ├─ Archive results (30 days)
│ └─ Upload to artifact storage
│
│ Stage 6: NOTIFY
│ ├─ Slack message → #performance-testing
│ ├─ Email to team
│ └─ Dashboard update
│
└────────────────────────────────────────────────────────┘
             ↓
┌────────────────────────────────────────────────────────┐
│ RESULTS STORAGE                                        │
├────────────────────────────────────────────────────────┤
│
│ GitHub/GitLab/Jenkins Artifacts:
│ ├─ jmeter-results.csv
│ ├─ jmeter.log
│ ├─ html-report/
│ └─ summary-metrics.json
│
│ Trend Analysis:
│ ├─ Historical results (last 30 days)
│ ├─ Performance trends
│ ├─ Error rate patterns
│ └─ Capacity planning data
│
└────────────────────────────────────────────────────────┘
             ↓
┌────────────────────────────────────────────────────────┐
│ ALERTING                                               │
├────────────────────────────────────────────────────────┤
│
│ RED Alert (immediate action):
│ ├─ Error rate > 5%
│ ├─ P99 response time > 10s
│ └─ Test failed to complete
│
│ YELLOW Alert (monitor):
│ ├─ Error rate > 1%
│ ├─ P95 response time > 2s
│ └─ Performance degradation > 10%
│
└────────────────────────────────────────────────────────┘
```

---

These diagrams show how the complete system works together to provide
production-ready, maintainable, and scalable performance testing.
