package com.lmscrm.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.Map;

/**
 * Small data fixes that Hibernate's automatic schema update can't do on an existing database.
 *
 * Hibernate guards every enum column with a database check constraint listing the allowed values, and it never
 * updates that list. So when a status gains a new value (say PARTIAL for payments) the live database would refuse
 * to save it. This removes those constraints (Java already checks the values) and renames old status values.
 * Every step is safe to run again, and runs before anything else reads the data.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SchemaUpgrade implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrade.class);

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public SchemaUpgrade(DataSource dataSource) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public void run(ApplicationArguments args) {
        String product;
        try (Connection c = dataSource.getConnection()) {
            product = c.getMetaData().getDatabaseProductName();
        } catch (Exception e) {
            log.warn("Schema upgrade skipped: {}", e.getMessage());
            return;
        }
        if (product.toLowerCase().contains("postgres")) dropPostgresEnumChecks();
        else if (product.toLowerCase().contains("h2")) relaxH2Enums();

        // Student statuses were renamed: Graduated -> Finished, Dropped -> Cancelled. Leads moved to their own pipeline.
        update("update app_user set status = 'FINISHED' where status = 'GRADUATED'");
        update("update app_user set status = 'CANCELLED' where status = 'DROPPED'");
        update("update app_user set status = 'PAUSED' where status = 'LEAD'");
    }

    private void dropPostgresEnumChecks() {
        List<Map<String, Object>> checks = jdbc.queryForList("""
                select t.relname as tbl, c.conname as name
                from pg_constraint c
                join pg_class t on t.oid = c.conrelid
                join pg_namespace n on n.oid = t.relnamespace
                where c.contype = 'c' and n.nspname = current_schema()
                  and pg_get_constraintdef(c.oid) like '%= ANY (%ARRAY[%'
                """);
        for (Map<String, Object> row : checks) {
            String sql = "alter table \"" + row.get("tbl") + "\" drop constraint if exists \"" + row.get("name") + "\"";
            update(sql);
        }
        if (!checks.isEmpty()) log.info("Removed {} enum check constraint(s)", checks.size());
    }

    private void relaxH2Enums() {
        List<Map<String, Object>> enums = jdbc.queryForList("""
                select table_name as tbl, column_name as col from information_schema.columns
                where table_schema = 'PUBLIC' and data_type = 'ENUM'
                """);
        for (Map<String, Object> row : enums) {
            update("alter table \"" + row.get("tbl") + "\" alter column \"" + row.get("col") + "\" set data type varchar(255)");
        }
        List<Map<String, Object>> checks = jdbc.queryForList("""
                select tc.table_name as tbl, tc.constraint_name as name
                from information_schema.table_constraints tc
                join information_schema.check_constraints cc on cc.constraint_name = tc.constraint_name
                where tc.table_schema = 'PUBLIC' and tc.constraint_type = 'CHECK' and upper(cc.check_clause) like '% IN(%'
                """);
        for (Map<String, Object> row : checks) {
            update("alter table \"" + row.get("tbl") + "\" drop constraint if exists \"" + row.get("name") + "\"");
        }
    }

    private void update(String sql) {
        try {
            int n = jdbc.update(sql);
            if (n > 0) log.info("{} -> {} row(s)", sql, n);
        } catch (Exception e) {
            log.warn("Schema upgrade step failed ({}): {}", sql, e.getMessage());
        }
    }
}
