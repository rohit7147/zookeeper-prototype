package com.zookeeper.prototype.configuration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariConfigMXBean;
import com.zaxxer.hikari.HikariDataSource;
import com.zookeeper.prototype.constants.CommonConstants;

@Configuration
@RefreshScope
public class CustomHikariDataSource {
	
	private static final Logger log = LoggerFactory.getLogger(PropertiesConfiguration.class);
	
	@Autowired
	private Environment env;
	
	@Value("${db.url}")
	private String dbUrl;
	
	@Value("${db.uname}")
	private String uName;
	
	@Value("${db.password}")
	private String dbPwd;
	
	@Autowired
	private ApplicationContext appContext;

	@Bean(name = "hikariDataSource")
    public HikariDataSource loadCatalogAdmDb() throws Exception {
		log.info("Initiating database connection...");
		log.info("url: {}", dbUrl);
        log.info("uname: {}", uName);
        log.info("pwd: {}", dbPwd);
        log.info("minConn: {}", env.getProperty(CommonConstants.MIN_IDLE_CONN));
        log.info("poolSize: {}", env.getProperty(CommonConstants.MAX_POOL_SIZE));
		HikariConfig hikariConfig = new HikariConfig();		       
        hikariConfig.setJdbcUrl(dbUrl);
        hikariConfig.setUsername(uName);
        hikariConfig.setPassword(dbPwd);
        hikariConfig.setMinimumIdle(Integer.parseInt(env.getProperty(CommonConstants.MIN_IDLE_CONN)));
        hikariConfig.setMaximumPoolSize(Integer.parseInt(env.getProperty(CommonConstants.MAX_POOL_SIZE)));
        hikariConfig.setIdleTimeout(10000);
        hikariConfig.setMaxLifetime(10000);          // 60 seconds - max connection lifetime
        hikariConfig.setConnectionTimeout(10000);    // 10 seconds - wait for connection
        hikariConfig.setKeepaliveTime(150000);
        HikariDataSource ds = new HikariDataSource(hikariConfig);
        log.info("Database communication established");
        return ds;
    }
	
	public void refreshHikariPool() {
		HikariDataSource dataSource = (HikariDataSource) appContext.getBean("hikariDataSource");
		HikariConfigMXBean configBean = dataSource.getHikariConfigMXBean();
		// Update password - this affects NEW connections only
		configBean.setPassword(dbPwd);
        log.info("  ✅ Credentials updated");
        
        // Force pool to use new credentials by soft-evicting existing connections
        dataSource.getHikariPoolMXBean().softEvictConnections();
        
        log.info("  ✅ Existing connections evicted - new connections will use new credentials");
        log.info("🔄 HikariDataSource refresh complete!");
	}
}
