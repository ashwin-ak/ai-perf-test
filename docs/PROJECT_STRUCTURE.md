# Project Structure

## Root Directory
```
ai-perf-test/
├── jmeter/                          # JMeter test plans and scripts
│   ├── test-plans/                  # JMX test plan files
│   │   ├── Performance_Test_Plan.jmx    # Main test plan
│   │   └── simple-test-plan.jmx         # Simple example
│   ├── fragments/                   # Reusable JMeter components
│   │   ├── AuthenticationSetup.jmx
│   │   ├── CommonHeaders.jmx
│   │   ├── ResponseValidation.jmx
│   │   └── TenantMetrics.jmx
│   ├── scripts/                     # Groovy JSR223 scripts
│   │   ├── behavior-loader/          # Load YAML behaviors
│   │   ├── tenant-context/           # Initialize tenant context
│   │   └── sampler-control/          # Dynamic sampler control
│   ├── TEST_PLAN_ARCHITECTURE.txt   # Detailed JMeter architecture guide
│   └── TEMPLATE_STRUCTURE.txt       # JMeter component templates
│
├── config/                          # Configuration files
│   ├── behaviors/                   # UI behavior definitions (versioned)
│   │   ├── v1/
│   │   │   ├── ui-behavior.yaml     # Main behavior definitions
│   │   │   └── behavior-flows.csv   # Behavior composition matrix
│   │   └── v2/                      # Future version
│   ├── tenants/                     # Tenant configurations
│   │   ├── tenants.yaml             # Master tenant definitions
│   │   ├── tenants.csv              # Tenant CSV for JMeter
│   │   └── tenants-3-sample.csv     # Small subset for dev testing
│   └── timers/                      # Think time profiles
│       └── think-time.yaml          # User type think time definitions
│
├── data/                            # Test data
│   ├── pools/                       # Test data pools
│   │   └── test-data.csv            # Sample test data
│   └── seeds/                       # Baseline data for setup
│
├── playwright/                      # Playwright scripts (behavior discovery only)
│   ├── behavior-capture/
│   │   └── capture-behaviors.spec.ts    # Record UI behavior API sequences
│   ├── validators/
│   │   └── behavior-validation.spec.ts  # Validate JMeter vs recorded behavior
│   └── traces/                      # Recorded trace files (execution artifacts)
│       └── .gitkeep
│
├── scripts/                         # Helper scripts
│   ├── ci-cd/
│   │   ├── run-performance-test.sh  # Execute test with pre-configured modes
│   │   ├── generate-tenants.py      # Generate scaled tenant configs
│   │   └── CI_CD_INTEGRATION.md     # GitHub Actions, Jenkins, GitLab examples
│   ├── kubernetes/                  # Kubernetes distributed testing
│   │   ├── jmeter-controller.yaml
│   │   └── jmeter-workers.yaml
│   └── docker/                      # Docker configurations
│       └── Dockerfile
│
├── results/                         # Test execution results (generated)
│   ├── .gitkeep
│   ├── jmeter-results.csv           # Results in CSV format
│   ├── jmeter.log                   # JMeter execution log
│   └── html-report/                 # Generated HTML dashboard
│
├── docs/                            # Additional documentation
│   ├── ARCHITECTURE.md              # System design overview
│   ├── BEHAVIOR_DEFINITION_GUIDE.md # How to capture behaviors
│   ├── TENANT_SETUP.md              # Multi-tenant configuration details
│   ├── TROUBLESHOOTING.md           # Common issues and solutions
│   └── EXAMPLES.md                  # Concrete example scenarios
│
├── jmeter.properties                # JMeter global properties
├── playwright.config.ts             # Playwright configuration
├── package.json                     # Node.js dependencies
├── .gitignore                       # Git ignore rules
├── README.md                        # Main project documentation
└── QUICK_START.md                   # Quick getting started guide
```

## Key Files Explained

### jmeter.properties
Global configuration for JMeter execution. Includes:
- Test mode configurations
- Behavior and tenant file paths
- Think time settings
- Request/response timeouts
- Result output formats

### config/behaviors/v1/ui-behavior.yaml
Master behavior definitions. Each behavior maps to:
- User journeys (e.g., "login", "dashboard_load")
- API call sequences (method, URL, timing, assertions)
- Parallel execution patterns
- Think time profiles

### config/tenants/tenants.yaml
Multi-tenant catalog with:
- 30-100+ tenant definitions
- Base URLs and regions
- Authentication mechanisms and credentials
- Custom headers
- Data pools for isolation

### config/timers/think-time.yaml
Realistic user pacing models:
- Gaussian distributions (realistic variation)
- Profiles for user types (viewer, operator, power_user, admin)
- Per-behavior customization

### jmeter/scripts/behavior-loader/BehaviorLoader.groovy
JSR223 script that:
- Loads behavior YAML at test startup
- Caches definitions for sampler access
- Provides API sequences to JMeter components

### jmeter/scripts/tenant-context/TenantContextInit.groovy
Per-thread initialization script:
- Loads tenant from CSV row
- Initializes auth (OAuth2, API key, etc.)
- Sets tenant-specific headers and variables

### jmeter/scripts/sampler-control/DynamicSamplerControl.groovy
Dynamic sampler control:
- Determines if sampler should execute
- Gets timeout/assertions from behavior definition
- Enables behavior-driven execution

### playwright/behavior-capture/capture-behaviors.spec.ts
Playwright test suite for behavior discovery:
- Records real UI interactions
- Intercepts API calls
- Extracts API sequences for YAML

### scripts/ci-cd/run-performance-test.sh
Test execution script with:
- Pre-configured modes (smoke, load, stress, endurance)
- Prerequisites validation
- Result analysis and reporting

## Setting Up New Tests

1. **Capture Behavior** (one-time per UI flow)
   ```bash
   npm run capture-behaviors -- --grep "Login"
   # Output: API sequence logged to console
   # Copy to config/behaviors/v1/ui-behavior.yaml
   ```

2. **Configure Tenants**
   ```yaml
   # Add to config/tenants/tenants.yaml
   your-tenant:
     baseUrl: https://your-url
     authType: oauth2
     ...
   ```

3. **Add to Tenant CSV**
   ```csv
   your-tenant,true,mixed,50,"Your Tenant Description"
   ```

4. **Build JMeter Test Plan**
   - Use Template Structure guidance
   - Create Transaction Controllers per behavior
   - Add Parallel Controllers for parallel APIs
   - Reference timers from think-time.yaml

5. **Run Test**
   ```bash
   ./scripts/ci-cd/run-performance-test.sh smoke
   ./scripts/ci-cd/run-performance-test.sh load
   ```

## File Naming Conventions

- **Behaviors**: snake_case (login, dashboard_load, search_results)
- **Tenants**: kebab-case (acme-corp, global-finance)
- **Versions**: v1, v2, v3 (in directory names)
- **Results**: {mode}_{timestamp}/ (smoke_20260208_120000/)
- **Scripts**: kebab-case with extensions (.sh, .py, .ts)

## Size Estimates

Small Project (for development):
- 5-10 behaviors
- 8-10 tenants
- 5-10 users per tenant
- Smoke tests: 5 minutes

Medium Project (staging):
- 15-20 behaviors
- 30-50 tenants
- 5-10 users per tenant
- Load tests: 10-15 minutes

Large Project (production baseline):
- 25-40 behaviors
- 100+ tenants
- 5-10 users per tenant
- Stress tests: 20+ minutes
