/*
 * TENANT CONTEXT INITIALIZATION - JSR223 Groovy Script for JMeter
 * 
 * Purpose: Initialize tenant context for each thread
 * Loads tenant config, auth credentials, and sets up request headers
 * 
 * Location: jmeter/scripts/tenant-context/TenantContextInit.groovy
 * Usage: Add as Setup Thread Group element or Preprocessor
 * 
 * Input Variables:
 *   - tenant_name: Name of the tenant to initialize (from CSV)
 *   - behavior_version: Behavior version (from BehaviorLoader)
 * 
 * Dependencies:
 *   - SnakeYAML library in JMeter classpath
 *   - tenants.yaml in config/tenants/
 */

import org.yaml.snakeyaml.Yaml
import java.io.File
import java.util.Base64
import java.time.Instant

class TenantContextInit {
    
    private static Map<String, Map> tenantCache = [:]
    
    /**
     * Load tenant configuration from YAML
     */
    static void loadTenantConfig(String tenantName, props, vars) {
        log.info("Initializing context for tenant: ${tenantName}")
        
        try {
            String tenantFile = "config/tenants/tenants.yaml"
            
            if (!new File(tenantFile).exists()) {
                throw new FileNotFoundException("Tenants file not found: ${tenantFile}")
            }
            
            Yaml yaml = new Yaml()
            FileInputStream input = new FileInputStream(new File(tenantFile))
            Map<String, Object> tenantDef = yaml.load(input)
            input.close()
            
            // Get tenant config
            Map tenants = tenantDef.get("tenants", [:]) as Map
            Map tenantConfig = tenants.get(tenantName) as Map
            
            if (!tenantConfig) {
                throw new IllegalArgumentException("Tenant not found: ${tenantName}")
            }
            
            // Check if enabled
            if (!tenantConfig.get("enabled", true) as boolean) {
                throw new IllegalArgumentException("Tenant is disabled: ${tenantName}")
            }
            
            // Store tenant context in variables for use by samplers
            vars.put("tenant_name", tenantName)
            vars.put("tenant_base_url", tenantConfig.get("baseUrl", "") as String)
            vars.put("tenant_region", tenantConfig.get("region", "") as String)
            vars.put("tenant_tier", tenantConfig.get("tier", "") as String)
            vars.put("tenant_isolation_level", tenantConfig.get("isolationLevel", "") as String)
            vars.put("tenant_data_pool", tenantConfig.get("dataPool", "") as String)
            
            // Initialize authentication based on auth type
            String authType = tenantConfig.get("authType", "none") as String
            initializeAuth(authType, tenantName, tenantConfig, props, vars)
            
            // Set tenant-specific headers
            setTenantHeaders(tenantConfig, vars)
            
            // Cache for metrics reporting
            vars.put("tenant_test_start_time", System.currentTimeMillis().toString())
            
            log.info("✓ Tenant context initialized: ${tenantName} (${tenantConfig.get("tier")})")
            
        } catch (Exception e) {
            log.error("Failed to initialize tenant context: ${e.message}", e)
            throw new RuntimeException("Tenant context initialization failed", e)
        }
    }
    
    /**
     * Initialize authentication based on tenant auth type
     * Supports: oauth2, api-key, saml, basic
     */
    private static void initializeAuth(String authType, String tenantName, 
                                       Map tenantConfig, props, vars) {
        
        switch(authType) {
            case "oauth2":
                initializeOAuth2(tenantName, tenantConfig, props, vars)
                break
            case "api-key":
                initializeApiKey(tenantConfig, vars)
                break
            case "saml":
                initializeSAML(tenantConfig, vars)
                break
            case "basic":
                initializeBasicAuth(tenantConfig, vars)
                break
            default:
                log.warn("Unknown auth type: ${authType}, skipping auth init")
        }
    }
    
    /**
     * OAuth2 token initialization
     * In production, would call /oauth/token and cache token with expiry
     */
    private static void initializeOAuth2(String tenantName, Map tenantConfig, 
                                         props, vars) {
        try {
            String clientId = resolveEnvVar(tenantConfig.get("clientId", "") as String)
            String clientSecret = resolveEnvVar(tenantConfig.get("clientSecret", "") as String)
            String authEndpoint = tenantConfig.get("authEndpoint", "") as String
            String scope = tenantConfig.get("scope", "api:read api:write") as String
            
            log.debug("Authenticating tenant ${tenantName} via OAuth2: ${authEndpoint}")
            
            // TODO: Implement actual token fetch via HTTP request
            // For now, store credentials for auth sampler to handle
            vars.put("oauth2_client_id", clientId)
            vars.put("oauth2_client_secret", clientSecret)
            vars.put("oauth2_auth_endpoint", authEndpoint)
            vars.put("oauth2_scope", scope)
            
            // Placeholder for token (would be fetched by dedicated sampler)
            vars.put("oauth2_token", "placeholder_token_\${tenantName}")
            vars.put("oauth2_token_type", "Bearer")
            
            log.info("OAuth2 credentials configured for: ${tenantName}")
            
        } catch (Exception e) {
            log.error("OAuth2 initialization failed: ${e.message}")
            throw e
        }
    }
    
    /**
     * API Key initialization
     */
    private static void initializeApiKey(Map tenantConfig, vars) {
        String apiKey = resolveEnvVar(tenantConfig.get("apiKey", "") as String)
        vars.put("api_key", apiKey)
        vars.put("auth_type", "api-key")
        log.debug("API key configured")
    }
    
    /**
     * SAML initialization
     */
    private static void initializeSAML(Map tenantConfig, vars) {
        String samlMetadataUrl = tenantConfig.get("samlMetadataUrl", "") as String
        vars.put("saml_metadata_url", samlMetadataUrl)
        vars.put("auth_type", "saml")
        log.debug("SAML configured with metadata URL: ${samlMetadataUrl}")
    }
    
    /**
     * Basic Auth initialization
     */
    private static void initializeBasicAuth(Map tenantConfig, vars) {
        String username = resolveEnvVar(tenantConfig.get("username", "") as String)
        String password = resolveEnvVar(tenantConfig.get("password", "") as String)
        
        // Encode credentials
        String credentials = "${username}:${password}"
        String encoded = Base64.encoder.encodeToString(credentials.bytes)
        
        vars.put("basic_auth_header", "Basic ${encoded}")
        vars.put("auth_type", "basic")
        log.debug("Basic authentication configured")
    }
    
    /**
     * Set tenant-specific headers from config
     * These headers are added to all requests for this tenant
     */
    private static void setTenantHeaders(Map tenantConfig, vars) {
        Map headers = tenantConfig.get("headers", [:]) as Map
        
        headers.each { String headerName, Object headerValue ->
            String resolvedValue = resolveEnvVar(headerValue.toString())
            vars.put("header_${headerName}", resolvedValue)
            log.debug("Set header: ${headerName} = ${resolvedValue}")
        }
    }
    
    /**
     * Resolve environment variables in config values
     * Format: ${ENV_VAR_NAME}
     */
    private static String resolveEnvVar(String value) {
        if (!value) return ""
        
        // Pattern: ${VAR_NAME}
        return value.replaceAll(/\$\{([^}]+)\}/) { match ->
            String envVar = match[1]
            System.getenv(envVar) ?: match[0]  // Use env var or keep original
        }
    }
    
    /**
     * Get tenant configuration for current thread
     */
    static Map getTenantConfig(String tenantName, props) {
        if (!tenantCache.containsKey(tenantName)) {
            reloadTenantCache(tenantName)
        }
        return tenantCache.get(tenantName, [:])
    }
    
    /**
     * Reload tenant config from file (for test plan updates)
     */
    private static void reloadTenantCache(String tenantName) {
        try {
            Yaml yaml = new Yaml()
            FileInputStream input = new FileInputStream(new File("config/tenants/tenants.yaml"))
            Map<String, Object> tenantDef = yaml.load(input)
            input.close()
            
            Map tenants = tenantDef.get("tenants", [:]) as Map
            Map config = tenants.get(tenantName, [:]) as Map
            
            tenantCache.put(tenantName, config)
        } catch (Exception e) {
            log.error("Failed to reload tenant cache: ${e.message}")
        }
    }
    
    /**
     * Validate tenant connectivity (health check)
     */
    static boolean validateTenantConnectivity(vars) {
        String baseUrl = vars.get("tenant_base_url")
        
        try {
            // Attempt HEAD request to base URL
            URL url = new URL(baseUrl)
            HttpURLConnection conn = url.openConnection() as HttpURLConnection
            conn.setRequestMethod("HEAD")
            conn.setConnectTimeout(5000)
            conn.setReadTimeout(5000)
            
            int responseCode = conn.getResponseCode()
            conn.disconnect()
            
            if (responseCode >= 200 && responseCode < 400) {
                log.info("✓ Tenant connectivity verified: ${baseUrl}")
                return true
            } else {
                log.warn("✗ Tenant returned status ${responseCode}: ${baseUrl}")
                return false
            }
        } catch (Exception e) {
            log.error("Tenant connectivity check failed: ${e.message}")
            return false
        }
    }
}

// Entry point: Initialize tenant context for this thread
try {
    String tenantName = vars.get("tenant_name")
    if (!tenantName) {
        throw new IllegalArgumentException("tenant_name variable not set")
    }
    
    TenantContextInit.loadTenantConfig(tenantName, props, vars)
    
    // Optional: Validate connectivity
    if (props.get("validate_tenant_connectivity", "false") == "true") {
        TenantContextInit.validateTenantConnectivity(vars)
    }
    
    log.info("Tenant context initialization complete")
} catch (Exception e) {
    log.error("Tenant context initialization failed: ${e.message}", e)
}
