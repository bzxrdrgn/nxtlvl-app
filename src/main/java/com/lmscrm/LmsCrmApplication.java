package com.lmscrm;

import com.lmscrm.config.DatabaseUrl;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class LmsCrmApplication {
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(LmsCrmApplication.class);
        // On Vercel (or any host that hands out a postgres://... DATABASE_URL), switch to PostgreSQL automatically.
        if (DatabaseUrl.applyFromEnvironment(System.getenv())) app.setAdditionalProfiles("postgres");
        app.run(args);
    }
}
