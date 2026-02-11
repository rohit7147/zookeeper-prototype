package com.zookeeper.prototype.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zookeeper.prototype.configuration.PropertiesConfiguration;

@RestController
public class TestController {

    @Autowired
    private PropertiesConfiguration propertiesConfiguration;

    @Autowired
    private Environment env;

    @Value("${db.url:NOT_FOUND}")
    private String dbUrl;

    @GetMapping("/ping")
    public String ping() {
        return "Pong";
    }

    @GetMapping("/props")
    public Map<String, String> fetchAllProps() {
        return propertiesConfiguration.getAllProperties();
    }

    @GetMapping("/backComp")
    public Map<String, String> checkBackWardCompatibility() {
        Map<String, String> m = new HashMap<>();
        m.put("db.url@Value", dbUrl);
        m.put("db.url.env", env.getProperty("db.url"));
        return m;
    }
}
