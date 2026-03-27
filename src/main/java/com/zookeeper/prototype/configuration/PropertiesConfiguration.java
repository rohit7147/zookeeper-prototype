// filepath: /Users/b0225645/Desktop/WorkSpace/zookeeper-prototype/src/main/java/com/zookeeper/prototype/configuration/PropertiesConfiguration.java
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

@Configuration
public class PropertiesConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(PropertiesConfiguration.class);

    @Value("${zookeeper.connect-string}")
    private String zkConnectString;

    @Value("${zookeeper.session-timeout}")
    private int sessionTimeout;

    @Value("${zookeeper.config-path}")
    private String configPath;

    @Autowired
    private ConfigurableEnvironment environment;

    @Autowired
    private CustomHikariDataSource customDataSource;
    
    @Autowired
    private ContextRefresher contextRefresher;

    @Autowired
    private RefreshScope refreshScope;

    private ZooKeeper zooKeeper;
    
    private final Map<String, String> cachedProperties = new ConcurrentHashMap<>();

    @Bean(name = "zookeeperClient")
    public ZooKeeper zookeeperClient() throws Exception {
        logger.info("Initializing ZooKeeper client for watchers...");

        this.zooKeeper = new ZooKeeper(zkConnectString, sessionTimeout, event -> {
            logger.debug("ZooKeeper Event: {}", event);
        });

        return zooKeeper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void setupWatchersAndSyncCache() {
        logger.info("═══════════════════════════════════════════════════════════");
        logger.info("  SETTING UP ZOOKEEPER WATCHERS");
        logger.info("═══════════════════════════════════════════════════════════");

        try {
            if (zooKeeper.exists(configPath, false) == null) {
                logger.error("✗ Config path does not exist: {}", configPath);
                return;
            }

            List<String> children = zooKeeper.getChildren(configPath, false);
            logger.info("✓ Setting up watchers for {} properties...", children.size());

            for (String child : children) {
                loadPropertyWithWatcher(child);
            }

            logger.info("✓ All watchers set up successfully!");
            logger.info("═══════════════════════════════════════════════════════════");

        } catch (KeeperException | InterruptedException e) {
            logger.error("✗ Error setting up watchers: {}", e.getMessage(), e);
        }
    }

    private void loadPropertyWithWatcher(String propertyName) throws KeeperException, InterruptedException {
        String nodePath = configPath + "/" + propertyName;
        
        byte[] data = zooKeeper.getData(nodePath, event -> {
            if (event.getType() == Watcher.Event.EventType.NodeDataChanged) {
                logger.info("🔔 Property change detected: {}", propertyName);
                handlePropertyChanged(propertyName);
            }
        }, null);

        if (data != null) {
            String value = new String(data);
            cachedProperties.put(propertyName, value);
        }
    }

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

            // Step 1: Update Spring Environment
            updateSpringEnvironment(propertyName, newValue);

            logger.warn("═══════════════════════════════════════════════════════════");
            logger.warn("  🔄 PROPERTY CHANGED!");
            logger.warn("     Property: {}", propertyName);
            logger.warn("     Old: {}", maskSensitive(propertyName, oldValue));
            logger.warn("     New: {}", maskSensitive(propertyName, newValue));
            logger.warn("═══════════════════════════════════════════════════════════");

            // Step 2: Trigger @RefreshScope bean refresh
            refreshBeans();

        } catch (InterruptedException | KeeperException e) {
            logger.error("✗ Error handling property change: {}", e.getMessage(), e);
        }
    }

    private void updateSpringEnvironment(String propertyName, String newValue) {
        try {
            MutablePropertySources propertySources = environment.getPropertySources();
            String sourceName = ZookeeperPropertySourceInitializer.PROPERTY_SOURCE_NAME;

            if (propertySources.contains(sourceName)) {
                MapPropertySource existingSource = (MapPropertySource) propertySources.get(sourceName);
                Map<String, Object> updatedProperties = new HashMap<>(existingSource.getSource());
                updatedProperties.put(propertyName, newValue);
                propertySources.replace(sourceName, new MapPropertySource(sourceName, updatedProperties));
                logger.info("  ✓ Environment updated: {}", propertyName);
            } else {
                // PropertySource doesn't exist yet, create it
                Map<String, Object> newProperties = new HashMap<>();
                newProperties.put(propertyName, newValue);
                propertySources.addFirst(new MapPropertySource(sourceName, newProperties));
                logger.info("  ✓ Environment created with: {}", propertyName);
            }
        } catch (Exception e) {
            logger.error("✗ Error updating Environment: {}", e.getMessage(), e);
        }
    }

    private void refreshBeans() {
        try {
            logger.info("  🔄 Refreshing @RefreshScope beans...");
            // Step 1: Refresh environment/context
            contextRefresher.refresh();
            // Step 2: Force recreate all @RefreshScope beans
            refreshScope.refreshAll();
            customDataSource.refreshHikariPool();
            logger.info("  ✓ Beans refreshed!");
        } catch (Exception e) {
            logger.error("  ✗ Error refreshing beans: {}", e.getMessage(), e);
        }
    }

    private String maskSensitive(String propertyName, String value) {
        if (propertyName.toLowerCase().contains("password") || 
            propertyName.toLowerCase().contains("secret")) {
            return "****";
        }
        return value;
    }

    public Map<String, String> getAllProperties() {
        return new HashMap<>(cachedProperties);
    }

    public String getProperty(String key) {
        return cachedProperties.get(key);
    }
}