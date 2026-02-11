package com.zookeeper.prototype.configuration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

@Order(Ordered.HIGHEST_PRECEDENCE)
public class ZookeeperPropertySourcePostProcessor implements EnvironmentPostProcessor {

    private static final Logger logger = LoggerFactory.getLogger(ZookeeperPropertySourcePostProcessor.class);

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        try {
            String zkConnectString = environment.getProperty("zookeeper.connect-string");
            String zkSessionTimeout = environment.getProperty("zookeeper.session-timeout", "3000");
            String zkConfigPath = environment.getProperty("zookeeper.config-path");

            if (zkConnectString == null || zkConfigPath == null) {
                logger.warn("⚠ ZooKeeper configuration not found. Skipping ZooKeeper property source.");
                return;
            }

            logger.info("✓ Initializing ZooKeeper PropertySource...");
            logger.info("  Connect String: {}", zkConnectString);
            logger.info("  Config Path: {}", zkConfigPath);

            // Wait for ZooKeeper connection to be established
            CountDownLatch connectedSignal = new CountDownLatch(1);
            ZooKeeper zooKeeper = new ZooKeeper(zkConnectString, Integer.parseInt(zkSessionTimeout), event -> {
                if (event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                    logger.info("🔗 ZooKeeper connected!");
                    connectedSignal.countDown();
                }
            });

            // Wait for connection with timeout
            if (!connectedSignal.await(10, TimeUnit.SECONDS)) {
                logger.error("✗ Timeout waiting for ZooKeeper connection");
                return;
            }

            // Load properties from ZooKeeper
            Map<String, Object> zkProperties = new HashMap<>();
            try {
                // Verify config path exists
                if (zooKeeper.exists(zkConfigPath, false) == null) {
                    logger.warn("⚠ Config path does not exist: {}", zkConfigPath);
                    return;
                }

                List<String> children = zooKeeper.getChildren(zkConfigPath, false);
                
                if (children != null && !children.isEmpty()) {
                    logger.info("  Found {} properties in ZooKeeper", children.size());
                    for (String propertyName : children) {
                        String nodePath = zkConfigPath + "/" + propertyName;
                        byte[] data = zooKeeper.getData(nodePath, false, null);
                        String propertyValue = new String(data);
                        zkProperties.put(propertyName, propertyValue);
                        logger.info("  ✓ Loaded from ZK: {} = {}", propertyName, propertyValue);
                    }
                    
                    // Register ZooKeeper properties as a PropertySource
                    PropertySource<?> zkPropertySource = new MapPropertySource("zookeeperPropertySource", zkProperties);
                    environment.getPropertySources().addFirst(zkPropertySource);
                    logger.info("✓ ZooKeeper PropertySource registered successfully with {} properties!", zkProperties.size());
                    
                } else {
                    logger.warn("⚠ No properties found in ZooKeeper path: {}", zkConfigPath);
                }
            } catch (Exception e) {
                logger.error("✗ Error loading ZooKeeper properties", e);
            }

        } catch (Exception e) {
            logger.error("✗ Error initializing ZooKeeper PropertySource", e);
        }
    }
}