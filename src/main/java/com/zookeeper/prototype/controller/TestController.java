package com.zookeeper.prototype.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zookeeper.prototype.configuration.PropertiesConfiguration;
import com.zookeeper.prototype.repository.TestRepository;

@RestController
@RefreshScope
public class TestController {

    @Autowired
    private PropertiesConfiguration propertiesConfiguration;

    @Autowired
    private Environment env;

    @Value("${db.uname:NOT_FOUND}")
    private String dbUrl;
    
    @Value("${db.password:NOT_FOUND}")
    private String dbPassword;
    
    @Autowired
    private TestRepository testRepo;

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
        m.put("db.pwd.@Value", dbPassword);
        m.put("db.pwd.env", env.getProperty("db.password"));
        return m;
    }
    
    @GetMapping("/testq")
    public String testQ() {
    	testRepo.testQuery();
    	return "Query Fired";
    }
    
    @GetMapping("/dbconf")
    public Map<String, String> dbconf() {
    	Map<String, String> m = testRepo.fetchDbConfig();
    	return m;
    }
}
