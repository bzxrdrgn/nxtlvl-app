package com.lmscrm.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Turns the postgres://user:password@host/db URL that Vercel's Postgres integrations (Neon, Supabase...) provide
 * into the JDBC settings Spring Boot expects (DB_URL, DB_USER, DB_PASSWORD).
 */
public final class DatabaseUrl {
    private DatabaseUrl() {}

    /** Returns true when a PostgreSQL database is configured, either directly (DB_URL) or through DATABASE_URL. */
    public static boolean applyFromEnvironment(Map<String, String> env) {
        if (notBlank(env.get("DB_URL"))) return env.get("DB_URL").startsWith("jdbc:postgresql:");
        String url = null;
        for (String name : new String[] {"DATABASE_URL", "NEON_DATABASE_URL", "POSTGRES_URL", "NEON_POSTGRES_URL"}) {
            if (notBlank(env.get(name))) { url = env.get(name); break; }
        }
        if (url == null) return false;
        Jdbc jdbc = toJdbc(url);
        System.setProperty("DB_URL", jdbc.url());
        if (jdbc.user() != null) System.setProperty("DB_USER", jdbc.user());
        if (jdbc.password() != null) System.setProperty("DB_PASSWORD", jdbc.password());
        return true;
    }

    public record Jdbc(String url, String user, String password) {}

    public static Jdbc toJdbc(String databaseUrl) {
        URI u = URI.create(databaseUrl.trim());
        if (!"postgres".equals(u.getScheme()) && !"postgresql".equals(u.getScheme()))
            throw new IllegalArgumentException("DATABASE_URL must start with postgres:// or postgresql://");
        String user = null, password = null;
        if (u.getRawUserInfo() != null) {
            String[] parts = u.getRawUserInfo().split(":", 2);
            user = decode(parts[0]);
            if (parts.length > 1) password = decode(parts[1]);
        }
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(u.getHost());
        if (u.getPort() > 0) jdbc.append(':').append(u.getPort());
        jdbc.append(u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath());
        String query = u.getRawQuery() == null ? "" : u.getRawQuery();
        // Connection poolers (PgBouncer in transaction mode, e.g. Neon "-pooler" hosts) don't keep server-side prepared statements.
        if (u.getHost() != null && u.getHost().contains("-pooler") && !query.contains("prepareThreshold")) {
            query = query.isEmpty() ? "prepareThreshold=0" : query + "&prepareThreshold=0";
        }
        if (!query.isEmpty()) jdbc.append('?').append(query);
        return new Jdbc(jdbc.toString(), user, password);
    }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    private static String decode(String s) { return URLDecoder.decode(s, StandardCharsets.UTF_8); }
}
