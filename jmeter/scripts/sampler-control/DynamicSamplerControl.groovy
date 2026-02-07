/*
 * DYNAMIC SAMPLER CONTROL - JSR223 Groovy Script for JMeter
 * 
 * Purpose: Dynamically enable/disable samplers based on behavior definitions
 * Allows JMeter to read behavior YAML and control sampler execution order
 * 
 * Location: jmeter/scripts/sampler-control/DynamicSamplerControl.groovy
 * Usage: Add as Preprocessor to each sampler that needs dynamic control
 * 
 * How it works:
 * 1. Read enabled behavior from context
 * 2. Get API sequence from behavior definition
 * 3. Enable only samplers that are part of the sequence
 * 4. Handle parallel execution groups
 */

import org.yaml.snakeyaml.Yaml
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DynamicSamplerControl {
    
    // Cache for parsed behaviors to avoid repeated YAML parsing
    private static Map<String, Map> behaviorCache = new ConcurrentHashMap<>()
    
    /**
     * Determine if a sampler should be enabled
     * 
     * Args:
     *   behaviorName: Name of the behavior (from context)
     *   apiName: Name of the API endpoint (sampler name)
     *   parallelGroup: Optional parallel execution group
     * 
     * Returns: true if sampler should execute, false otherwise
     */
    static boolean shouldEnableSampler(String behaviorName, String apiName, 
                                       String parallelGroup, vars, props) {
        try {
            // Get current behavior
            String currentBehavior = vars.get("current_behavior") ?: behaviorName
            
            if (currentBehavior != behaviorName) {
                return false  // Different behavior, skip this sampler
            }
            
            // Get behavior definition
            Map behavior = getBehaviorDefinition(behaviorName, props)
            
            if (!behavior) {
                log.warn("Behavior not found: ${behaviorName}")
                return false
            }
            
            // Check if behavior is enabled
            if (!(behavior.get("enabled", true) as boolean)) {
                log.debug("Behavior disabled: ${behaviorName}")
                return false
            }
            
            // Get API sequence
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            // Check if this API is in the sequence
            boolean apiInSequence = apiSequence.any { Map api ->
                api.get("name") == apiName
            }
            
            if (!apiInSequence) {
                log.debug("API not in behavior sequence: ${apiName}")
                return false
            }
            
            // If parallel group is specified, check if this API is in that group
            if (parallelGroup && !parallelGroup.isEmpty()) {
                boolean inGroup = apiSequence.any { Map api ->
                    api.get("name") == apiName && api.get("parallelGroup") == parallelGroup
                }
                
                if (!inGroup) {
                    log.debug("API not in parallel group: ${apiName} / ${parallelGroup}")
                    return false
                }
            }
            
            log.debug("✓ Sampler enabled: ${apiName} in behavior: ${behaviorName}")
            return true
            
        } catch (Exception e) {
            log.error("Error in shouldEnableSampler: ${e.message}", e)
            return false
        }
    }
    
    /**
     * Get execution order for a sampler within a behavior
     * Used for controlling sampler execution sequence
     */
    static int getExecutionOrder(String behaviorName, String apiName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            // Find index of this API
            int index = apiSequence.findIndexOf { Map api ->
                api.get("name") == apiName
            }
            
            return index >= 0 ? index : -1
        } catch (Exception e) {
            log.warn("Error getting execution order: ${e.message}")
            return -1
        }
    }
    
    /**
     * Get sampler timeout from behavior definition
     * Ensures realistic timeouts based on captured behavior
     */
    static int getSamplerTimeout(String behaviorName, String apiName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            Map apiDef = apiSequence.find { Map api ->
                api.get("name") == apiName
            }
            
            if (apiDef) {
                return apiDef.get("timeout_ms", 10000) as int
            }
            
            return 10000  // Default timeout
        } catch (Exception e) {
            log.warn("Error getting sampler timeout: ${e.message}")
            return 10000
        }
    }
    
    /**
     * Get expected response payload size from behavior definition
     * Useful for bandwidth simulation and verification
     */
    static int getPayloadSize(String behaviorName, String apiName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            Map apiDef = apiSequence.find { Map api ->
                api.get("name") == apiName
            }
            
            if (apiDef) {
                return apiDef.get("payload_size_bytes", 0) as int
            }
            
            return 0
        } catch (Exception e) {
            log.warn("Error getting payload size: ${e.message}")
            return 0
        }
    }
    
    /**
     * Get assertions for a sampler from behavior definition
     * Returns list of assertion definitions that sampler should execute
     */
    static List<Map> getAssertions(String behaviorName, String apiName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            Map apiDef = apiSequence.find { Map api ->
                api.get("name") == apiName
            }
            
            if (apiDef) {
                return apiDef.get("assertions", []) as List
            }
            
            return []
        } catch (Exception e) {
            log.warn("Error getting assertions: ${e.message}")
            return []
        }
    }
    
    /**
     * Check if sampler should be repeated
     * Some APIs may need multiple calls per behavior
     */
    static int getMaxRepeat(String behaviorName, String apiName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            Map apiDef = apiSequence.find { Map api ->
                api.get("name") == apiName
            }
            
            if (apiDef) {
                return apiDef.get("maxRepeat", 1) as int
            }
            
            return 1
        } catch (Exception e) {
            log.warn("Error getting max repeat: ${e.message}")
            return 1
        }
    }
    
    /**
     * Get behavior definition from cache or YAML
     */
    private static Map getBehaviorDefinition(String behaviorName, props) {
        if (behaviorCache.containsKey(behaviorName)) {
            return behaviorCache.get(behaviorName)
        }
        
        try {
            String behaviorVersion = props.get("behavior_version", "v1") as String
            String behaviorFile = "config/behaviors/${behaviorVersion}/ui-behavior.yaml"
            
            if (!new File(behaviorFile).exists()) {
                log.error("Behavior file not found: ${behaviorFile}")
                return [:]
            }
            
            Yaml yaml = new Yaml()
            FileInputStream input = new FileInputStream(new File(behaviorFile))
            Map<String, Object> behaviorDef = yaml.load(input)
            input.close()
            
            Map behaviors = behaviorDef.get("behaviors", [:]) as Map
            Map behavior = behaviors.get(behaviorName, [:]) as Map
            
            if (behavior) {
                behaviorCache.put(behaviorName, behavior)
            }
            
            return behavior
        } catch (Exception e) {
            log.error("Error loading behavior definition: ${e.message}")
            return [:]
        }
    }
    
    /**
     * Get behavior type (sequential, parallel, mixed)
     */
    static String getBehaviorType(String behaviorName, props) {
        try {
            Map behavior = getBehaviorDefinition(behaviorName, props)
            return behavior.get("type", "sequential") as String
        } catch (Exception e) {
            log.warn("Error getting behavior type: ${e.message}")
            return "sequential"
        }
    }
    
    /**
     * Validate sampler configuration against behavior definition
     * Returns validation result and error messages
     */
    static Map validateSamplerConfig(String behaviorName, String apiName, 
                                     String samplerName, props) {
        Map result = [valid: true, errors: []]
        
        try {
            List<Map> assertions = getAssertions(behaviorName, apiName, props)
            int timeout = getSamplerTimeout(behaviorName, apiName, props)
            
            // Check that sampler is configured with correct timeout
            if (timeout <= 0) {
                result.errors.add("Invalid timeout: ${timeout}")
                result.valid = false
            }
            
            // Check that assertions are defined
            if (assertions.isEmpty()) {
                log.warn("No assertions defined for: ${apiName}")
            }
            
            log.info("Sampler validation: ${samplerName} - ${result.valid ? '✓' : '✗'}")
            
        } catch (Exception e) {
            result.valid = false
            result.errors.add(e.message)
        }
        
        return result
    }
}

// Entry point: Export control to sampler scope
try {
    String behaviorName = vars.get("current_behavior", "")
    String samplerName = sampler.getName()
    
    // Extract API name from sampler name (usually matches behavior definition)
    // This assumes sampler name format: "GET /api/v1/endpoint" or similar
    String apiName = samplerName
    
    // Determine if this sampler should be enabled
    boolean shouldEnable = DynamicSamplerControl.shouldEnableSampler(
        behaviorName,
        apiName,
        "",  // No parallel group defaults
        vars,
        props
    )
    
    // Store decision in variables for logging/debugging
    vars.put("sampler_enabled", shouldEnable.toString())
    
    log.debug("Sampler control: ${samplerName} = ${shouldEnable}")
    
} catch (Exception e) {
    log.error("Dynamic sampler control error: ${e.message}", e)
}
