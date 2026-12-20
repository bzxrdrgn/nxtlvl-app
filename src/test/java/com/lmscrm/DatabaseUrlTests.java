package com.lmscrm;

import com.lmscrm.config.DatabaseUrl;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseUrlTests {

    @Test
    void convertsNeonStyleUrlToJdbc() {
        var jdbc = DatabaseUrl.toJdbc("postgresql://neondb_owner:p%40ss@ep-cool-1-pooler.us-east-1.aws.neon.tech/neondb?sslmode=require");
        assertThat(jdbc.url()).isEqualTo("jdbc:postgresql://ep-cool-1-pooler.us-east-1.aws.neon.tech/neondb?sslmode=require&prepareThreshold=0");
        assertThat(jdbc.user()).isEqualTo("neondb_owner");
        assertThat(jdbc.password()).isEqualTo("p@ss");
    }

    @Test
    void keepsPortAndAcceptsPostgresScheme() {
        var jdbc = DatabaseUrl.toJdbc("postgres://u:pw@db.example.com:6543/app");
        assertThat(jdbc.url()).isEqualTo("jdbc:postgresql://db.example.com:6543/app");
    }
}
