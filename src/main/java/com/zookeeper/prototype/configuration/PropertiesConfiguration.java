package com.zookeeper.prototype.configuration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

@Configuration
public class PropertiesConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(PropertiesConfiguration.class);

    @Value("${zookeeper.connect-string}")
    private String zkConnectString;

    @Value("${zookeeper.session-timeout}")
    private int sessionTimeout;

    @Value("${zookeeper.app-name}")
    private String appName;

    @Value("${zookeeper.config-path}")
    private String configPath;

    private ZooKeeper zooKeeper;
    private final Map<String, String> cachedProperties = new ConcurrentHashMap<>();

    @Bean(name = "zookeeperClient")
    public ZooKeeper zookeeperClient() throws Exception {
        logger.info("Initializing ZooKeeper client...");
        logger.info("Connect String: {}", zkConnectString);
        logger.info("Session Timeout: {}", sessionTimeout);
        logger.info("App Name: {}", appName);
        logger.info("Config Path: {}", configPath);
        
        zooKeeper = new ZooKeeper(zkConnectString, sessionTimeout, event -> {
            logger.info("ZooKeeper Event: {}", event);
        });
        
        return zooKeeper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void verifyZookeeperConnection() {
        try {
            if (zooKeeper != null && zooKeeper.getState().isAlive()) {
                logger.info("✓ ZooKeeper connection SUCCESSFUL!");
                logger.info("✓ Connected to: {}", zkConnectString);
                logger.info("✓ Session ID: {}", zooKeeper.getSessionId());
                
                // Try to verify config path exists or create it
                if (zooKeeper.exists(configPath, false) != null) {
                    logger.info("✓ Config path exists: {}", configPath);
                    
                    // Load all properties on startup
                    loadAllPropertiesFromZookeeper();
                    
                    // Set up watchers for real-time change detection
                    setupWatchersForAllProperties();
                } else {
                    logger.warn("⚠ Config path does not exist: {}", configPath);
                    logger.info("  Creating config path...");
                    createPathIfNotExists(configPath);
                }
            } else {
                logger.error("✗ ZooKeeper connection FAILED!");
            }
        } catch (Exception e) {
            logger.error("✗ Error verifying ZooKeeper connection: {}", e.getMessage(), e);
        }
    }

    /**
     * Load all properties from ZooKeeper on startup
     */
    private void loadAllPropertiesFromZookeeper() {
        try {
            List<String> children = zooKeeper.getChildren(configPath, false);
            
            if (children == null || children.isEmpty()) {
                logger.warn("⚠ No properties found in ZooKeeper path: {}", configPath);
                return;
            }
            
            logger.info("✓ Loading {} properties from ZooKeeper...", children.size());
            
            for (String propertyName : children) {
                String nodePath = configPath + "/" + propertyName;
                byte[] data = zooKeeper.getData(nodePath, false, null);
                String propertyValue = new String(data);
                
                cachedProperties.put(propertyName, propertyValue);
                logger.info("  ✓ Loaded: {} = {}", propertyName, propertyValue);
            }
            
            logger.info("✓ All properties loaded successfully!");
        } catch (InterruptedException | KeeperException e) {
            logger.error("✗ Error loading properties from ZooKeeper", e);
        }
    }

    /**
     * Set up watchers for all properties to detect real-time changes
     */
    private void setupWatchersForAllProperties() {
        try {
            List<String> children = zooKeeper.getChildren(configPath, false);
            
            if (children == null || children.isEmpty()) {
                logger.warn("⚠ No properties to watch");
                return;
            }
            
            logger.info("✓ Setting up watchers for {} properties...", children.size());
            
            for (String propertyName : children) {
                String nodePath = configPath + "/" + propertyName;
                
                // Set a watcher on each property node
                zooKeeper.getData(nodePath, event -> {
                    logger.info("🔔 ZooKeeper Event detected!");
                    logger.info("   Event Type: {}", event.getType());
                    logger.info("   Event State: {}", event.getState());
                    logger.info("   Event Path: {}", event.getPath());
                    
                    if (event.getType() == Watcher.Event.EventType.NodeDataChanged) {
                        handlePropertyChanged(propertyName);
                    } else if (event.getType() == Watcher.Event.EventType.NodeDeleted) {
                        handlePropertyDeleted(propertyName);
                    }
                }, null);
            }
            
            logger.info("✓ Watchers set up successfully!");
        } catch (InterruptedException | KeeperException e) {
            logger.error("✗ Error setting up watchers", e);
        }
    }

    /**
     * Handle property change event
     */
    private void handlePropertyChanged(String propertyName) {
        try {
            String nodePath = configPath + "/" + propertyName;
            byte[] data = zooKeeper.getData(nodePath, event -> {
                if (event.getType() == Watcher.Event.EventType.NodeDataChanged) {
                    handlePropertyChanged(propertyName);
                }
            }, null);
            
            String newValue = new String(data);
            String oldValue = cachedProperties.put(propertyName, newValue);
            
            logger.warn("🔄 PROPERTY CHANGED:");
            logger.warn("   Property: {}", propertyName);
            logger.warn("   Old Value: {}", oldValue);
            logger.warn("   New Value: {}", newValue);
            
        } catch (InterruptedException | KeeperException e) {
            logger.error("✗ Error handling property change for: {}", propertyName, e);
        }
    }

    /**
     * Handle property delete event
     */
    private void handlePropertyDeleted(String propertyName) {
        String oldValue = cachedProperties.remove(propertyName);
        
        logger.warn("🗑️  PROPERTY DELETED:");
        logger.warn("   Property: {}", propertyName);
        logger.warn("   Value: {}", oldValue);
    }

    /**
     * Get cached property value (loaded from ZooKeeper)
     */
    public String getPropertyValue(String propertyName) {
        return cachedProperties.getOrDefault(propertyName, null);
    }

    /**
     * Get all cached properties
     */
    public Map<String, String> getAllProperties() {
        return new HashMap<>(cachedProperties);
    }

    private void createPathIfNotExists(String path) throws Exception {
        String[] parts = path.split("/");
        StringBuilder currentPath = new StringBuilder();
        
        for (String part : parts) {
            if (part.isEmpty()) continue;
            currentPath.append("/").append(part);
            
            try {
                if (zooKeeper.exists(currentPath.toString(), false) == null) {
                    zooKeeper.create(currentPath.toString(), new byte[0], 
                        org.apache.zookeeper.ZooDefs.Ids.OPEN_ACL_UNSAFE, 
                        org.apache.zookeeper.CreateMode.PERSISTENT);
                    logger.info("Created path: {}", currentPath);
                }
            } catch (org.apache.zookeeper.KeeperException.NodeExistsException e) {
                // Path already exists, continue
            }
        }
    }
}