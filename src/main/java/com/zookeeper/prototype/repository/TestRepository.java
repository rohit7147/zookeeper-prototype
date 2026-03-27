package com.zookeeper.prototype.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;

import lombok.extern.slf4j.Slf4j;

@Repository
@Slf4j
public class TestRepository {
	
	@Autowired
	@Qualifier("hikariDataSource")
	private HikariDataSource dataSource;
	
	public void testQuery() {
		Connection conn = null;
		PreparedStatement stmt = null;
		ResultSet rs = null;
		try {
			conn = dataSource.getConnection();
			stmt = conn.prepareStatement("select * from test");
			rs = stmt.executeQuery();
			while(rs.next()) {
				log.info("Id: {}, dbName: {}, message: {}", rs.getInt(1), rs.getString(2), rs.getString(3));
			}
		} catch (SQLException sqe) {
			log.error("Error fetching data, errMsg: {}", sqe.getMessage());
		} finally {
			closeDbResources(conn, stmt, rs);
		}
	}
	
	private void closeDbResources(Connection conn, PreparedStatement stmt, ResultSet rs) {
		try {
			if(conn != null) conn.close();
			if(stmt != null) stmt.close();
			if(rs != null) rs.close();
		} catch(SQLException sqe) {
			log.error("Error closing db resources, errMSg: {}", sqe.getMessage());
		}
	}

	public Map<String, String> fetchDbConfig() {
		Map<String, String> m = new HashMap<>();
		try {
			m.put("url", dataSource.getJdbcUrl());
			m.put("uname", dataSource.getUsername());
			m.put("pwd", dataSource.getPassword());
			m.put("minConn", String.valueOf(dataSource.getMinimumIdle()));
			m.put("poolSize", String.valueOf(dataSource.getMaximumPoolSize()));
			
			// Pool statistics
            HikariPoolMXBean poolMXBean = dataSource.getHikariPoolMXBean();
            if (poolMXBean != null) {
                m.put("activeConnections", String.valueOf(poolMXBean.getActiveConnections()));
                m.put("idleConnections", String.valueOf(poolMXBean.getIdleConnections()));
                m.put("totalConnections", String.valueOf(poolMXBean.getTotalConnections()));
                m.put("threadsAwaitingConnection", String.valueOf(poolMXBean.getThreadsAwaitingConnection()));
            }
            
            // Timeout settings
            m.put("idleTimeout", String.valueOf(dataSource.getIdleTimeout()));
            m.put("maxLifetime", String.valueOf(dataSource.getMaxLifetime()));
            m.put("connectionTimeout", String.valueOf(dataSource.getConnectionTimeout()));
            
		} catch (Exception e) {
			log.error("Uncaught error fetching config: {}", e.getMessage());
		}
		return m;
	}
}
