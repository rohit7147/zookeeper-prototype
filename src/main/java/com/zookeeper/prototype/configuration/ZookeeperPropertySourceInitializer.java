package com.zookeeper.prototype.configuration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

public class ZookeeperPropertySourceInitializer 
        implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

    public static final String PROPERTY_SOURCE_NAME = "zookeeperPropertySource";

    @Override
    public int getOrder() {
        // Run after ConfigFileApplicationListener (which loads application.properties)
        return Ordered.HIGHEST_PRECEDENCE + 11;
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment environment = event.getEnvironment();

        // Skip if already processed (prevents duplicate processing)
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }

        // Now application.properties and application-ENV.properties are loaded
        String zkConnectString = environment.getProperty("zookeeper.connect-string");
        String zkSessionTimeout = environment.getProperty("zookeeper.session-timeout", "3000");
        String zkConfigPath = environment.getProperty("zookeeper.config-path");

        // Validate configuration
        if (zkConnectString == null || zkConfigPath == null) {
            System.out.println("═══════════════════════════════════════════════════════════");
            System.out.println("  ⚠ ZOOKEEPER: Missing configuration in application.properties");
            System.out.println("  Required: zookeeper.connect-string, zookeeper.config-path");
            System.out.println("═══════════════════════════════════════════════════════════");
            return;
        }

        System.out.println("═══════════════════════════════════════════════════════════");
        System.out.println("  ZOOKEEPER PROPERTY SOURCE INITIALIZATION");
        System.out.println("═══════════════════════════════════════════════════════════");
        System.out.println("  Connect String: " + zkConnectString);
        System.out.println("  Config Path: " + zkConfigPath);

        try {
            Map<String, Object> zkProperties = loadPropertiesFromZookeeper(
                zkConnectString,
                Integer.parseInt(zkSessionTimeout),
                zkConfigPath
            );

            if (!zkProperties.isEmpty()) {
                MapPropertySource propertySource = new MapPropertySource(PROPERTY_SOURCE_NAME, zkProperties);
                // Add with highest priority - overrides application.properties
                environment.getPropertySources().addFirst(propertySource);

                System.out.println("  ✓ Loaded " + zkProperties.size() + " properties from ZooKeeper");
                System.out.println("  ✓ Registered with HIGHEST priority");
            } else {
                System.out.println("  ⚠ No properties found in ZooKeeper path");
            }
            System.out.println("═══════════════════════════════════════════════════════════");

        } catch (Exception e) {
            System.out.println("  ✗ Failed to load from ZooKeeper: " + e.getMessage());
            System.out.println("═══════════════════════════════════════════════════════════");
        }
    }

    private Map<String, Object> loadPropertiesFromZookeeper(String connectString, int sessionTimeout, String configPath)
            throws Exception {

        Map<String, Object> properties = new HashMap<>();
        CountDownLatch connectedLatch = new CountDownLatch(1);

        ZooKeeper zooKeeper = new ZooKeeper(connectString, sessionTimeout, event -> {
            if (event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                connectedLatch.countDown();
            }
        });

        try {
            if (!connectedLatch.await(5, TimeUnit.SECONDS)) {
                throw new RuntimeException("ZooKeeper connection timeout");
            }

            if (zooKeeper.exists(configPath, false) == null) {
                System.out.println("  ⚠ Config path does not exist: " + configPath);
                return properties;
            }

            List<String> children = zooKeeper.getChildren(configPath, false);

            for (String child : children) {
                String nodePath = configPath + "/" + child;
                byte[] data = zooKeeper.getData(nodePath, false, null);
                if (data != null) {
                    String value = new String(data);
                    properties.put(child, value);
                    System.out.println("    ✓ " + child + " = " + maskSensitive(child, value));
                }
            }

        } finally {
            zooKeeper.close();
        }

        return properties;
    }

    private String maskSensitive(String key, String value) {
        if (key.toLowerCase().contains("password") || key.toLowerCase().contains("secret")) {
            return "****";
        }
        return value;
    }
}
