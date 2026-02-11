package com.zookeeper.prototype.configuration;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

@Configuration
public class ZookeeperPropertySourceRegistrar {

    private static final Logger logger = LoggerFactory.getLogger(ZookeeperPropertySourceRegistrar.class);

    @Autowired
    private ConfigurableEnvironment environment;

    @Autowired
    private PropertiesConfiguration propertiesConfiguration;

    @EventListener(ApplicationReadyEvent.class)
    public void registerZookeeperPropertiesWithSpring() {
        try {
            logger.info("✓ Registering ZooKeeper properties with Spring Environment...");
            
            // Get all properties from PropertiesConfiguration (which has already loaded them)
            Map<String, String> zkProperties = propertiesConfiguration.getAllProperties();
            
            if (zkProperties == null || zkProperties.isEmpty()) {
                logger.warn("⚠ No ZooKeeper properties to register");
                return;
            }

            logger.info("  Found {} ZooKeeper properties to register", zkProperties.size());
            
            // Convert to a format Spring understands
            Map<String, Object> springProperties = new HashMap<>(zkProperties);
            
            // Register as a PropertySource with highest priority
            PropertySource<?> zkPropertySource = new MapPropertySource("zookeeperProperties", springProperties);
            environment.getPropertySources().addFirst(zkPropertySource);

            // Log all registered properties
            for (Map.Entry<String, String> entry : zkProperties.entrySet()) {
                logger.info("  ✓ Registered: {} = {}", entry.getKey(), entry.getValue());
            }

            logger.info("✓ ZooKeeper properties successfully registered with Spring!");

        } catch (Exception e) {
            logger.error("✗ Error registering ZooKeeper properties with Spring", e);
        }
    }
}
