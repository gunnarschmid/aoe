package com.nassoman.aoe.account;

import org.apache.commons.lang3.Strings;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.jdbc.support.MetaDataAccessException;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;

/**
 * Tells which database the application runs on. Used to keep the development admin off
 * MariaDB, i.e. off production (UC-029 BR-05).
 */
@Component
public class DatabaseInfo {

    private final DataSource dataSource;

    public DatabaseInfo(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean isMariaDb() {
        try {
            String product = JdbcUtils.extractDatabaseMetaData(dataSource, DatabaseMetaData::getDatabaseProductName);
            return Strings.CI.contains(product, "MariaDB");
        } catch (MetaDataAccessException e) {
            // Unknown database: treat it like production.
            return true;
        }
    }
}
