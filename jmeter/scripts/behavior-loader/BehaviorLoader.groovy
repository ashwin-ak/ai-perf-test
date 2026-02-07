/*
 * BEHAVIOR LOADER - JSR223 Groovy Script for JMeter
 * 
 * Purpose: Load UI behavior definitions from YAML at test startup
 * Parses the behavior configuration and makes it available to samplers
 * 
 * Location: jmeter/scripts/behavior-loader/BehaviorLoader.groovy
 * Usage: Add as JSR223 Preprocessor in Test Plan or Thread Group Setup
 * 
 * Dependencies: 
 *   - Add SnakeYAML to JMeter classpath: yaml-1.32.jar
 *   - Behavior YAML files in config/behaviors/v1/
 */

import org.yaml.snakeyaml.Yaml
import java.io.FileInputStream
import java.io.File

class BehaviorLoader {
    
    private static Map<String, Object> behaviorCache = [:]
    private static String behaviorVersion = "v1"
    private static String behaviorBasePath = "config/behaviors"
    
    /**
     * Load behavior definitions from YAML file
     * Called once per test run (cached in props)
     */
    static void loadBehaviors(props) {
        log.info("Loading UI behavior definitions...")
        
        try {
            String behaviorFile = "${behaviorBasePath}/${behaviorVersion}/ui-behavior.yaml"
            
            if (!new File(behaviorFile).exists()) {
                throw new FileNotFoundException("Behavior file not found: ${behaviorFile}")
            }
            
            Yaml yaml = new Yaml()
            FileInputStream input = new FileInputStream(new File(behaviorFile))
            Map<String, Object> behaviorDef = yaml.load(input)
            input.close()
            
            // Extract behaviors map
            Map<String, Object> behaviors = behaviorDef.get("behaviors", [:]) as Map
            
            // Cache behaviors in properties for sampler access
            behaviors.each { String behaviorName, Object behaviorConfig ->
                props.put("behavior_${behaviorName}", behaviorConfig.toString())
                log.debug("Loaded behavior: ${behaviorName}")
            }
            
            // Store journey patterns for user journey selection
            Map<String, Object> journeyPatterns = behaviorDef.get("journey_patterns", [:]) as Map
            props.put("journey_patterns", journeyPatterns.toString())
            
            // Store metadata
            props.put("behavior_version", behaviorDef.get("version", "unknown"))
            props.put("behavior_last_updated", behaviorDef.get("lastUpdated", "unknown"))
            props.put("behavior_count", behaviors.size())
            
            log.info("✓ Loaded ${behaviors.size()} behaviors, version: ${behaviorDef.get('version')}")
            
        } catch (Exception e) {
            log.error("Failed to load behaviors: ${e.message}", e)
            throw new RuntimeException("Behavior loading failed", e)
        }
    }
    
    /**
     * Get API sequence for a specific behavior
     * Returns list of API calls in execution order
     */
    static List<Map> getApiSequence(String behaviorName, props) {
        try {
            String behaviorYaml = props.get("behavior_${behaviorName}") as String
            
            if (!behaviorYaml) {
                log.warn("Behavior not found: ${behaviorName}")
                return []
            }
            
            Yaml yaml = new Yaml()
            Map behavior = yaml.load(behaviorYaml) as Map
            List<Map> apiSequence = behavior.get("api_sequence", []) as List
            
            return apiSequence
        } catch (Exception e) {
            log.error("Error getting API sequence for ${behaviorName}: ${e.message}")
            return []
        }
    }
    
    /**
     * Get parallel groups from an API sequence
     * Identifies which samplers can be executed in parallel (same parallelGroup)
     */
    static Map<String, List<Map>> getParallelGroups(List<Map> apiSequence) {
        Map<String, List<Map>> groupedApis = [:]
        
        apiSequence.each { Map api ->
            String groupName = api.get("parallelGroup", "sequential_${api.name}") as String
            
            if (!groupedApis.containsKey(groupName)) {
                groupedApis.put(groupName, [])
            }
            
            groupedApis.get(groupName).add(api)
        }
        
        return groupedApis
    }
    
    /**
     * Check if a behavior is enabled
     */
    static boolean isBehaviorEnabled(String behaviorName, props) {
        try {
            String behaviorYaml = props.get("behavior_${behaviorName}") as String
            
            if (!behaviorYaml) {
                return false
            }
            
            Yaml yaml = new Yaml()
            Map behavior = yaml.load(behaviorYaml) as Map
            
            return behavior.get("enabled", true) as boolean
        } catch (Exception e) {
            log.warn("Error checking if behavior is enabled: ${e.message}")
            return false
        }
    }
    
    /**
     * Get assertions for an API call
     * Used by samplers for response validation
     */
    static List<Map> getAssertions(Map api) {
        return api.get("assertions", []) as List<Map>
    }
}

// Entry point: Load behaviors when this script runs
try {
    BehaviorLoader.loadBehaviors(props)
    log.info("Behavior loader initialized successfully")
} catch (Exception e) {
    log.error("Behavior loader failed to initialize: ${e.message}", e)
}
