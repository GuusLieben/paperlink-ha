package org.paperlink.rcp.storage;

import org.paperlink.rcp.protocol.MacFrames.Packet;
import org.paperlink.rcp.protocol.Payloads;
import org.paperlink.rcp.radio.RadioSettings;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

public final class Repository {
    private static final String TAG_QUERY = """
            SELECT tags.*, jobs.state AS image_state,
              coalesce(settings.alias, '') AS alias,
              coalesce(settings.interval, 1) AS interval
            FROM tags LEFT JOIN jobs USING(mac) LEFT JOIN settings USING(mac)
            """;
    private final String url;

    public Repository(Path database) { url = "jdbc:sqlite:" + database.toAbsolutePath(); }

    private Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout=5000");
            return connection;
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    @FunctionalInterface private interface Work<T> { T run(Connection connection) throws SQLException; }

    private <T> T execute(Work<T> work) {
        try (Connection connection = connect()) {
            return work.run(connection);
        } catch (SQLException e) { throw new IllegalStateException("SQLite operation failed", e); }
    }

    private <T> T transaction(Work<T> work) {
        return execute(connection -> {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        });
    }

    public void initialize() {
        execute(connection -> {
            try (Statement s = connection.createStatement()) {
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("""
                        CREATE TABLE IF NOT EXISTS tags (
                          mac TEXT PRIMARY KEY, hw INTEGER, battery INTEGER, temperature INTEGER,
                          firmware INTEGER, rssi INTEGER, lqi INTEGER, last_seen REAL)
                        """);
                s.execute("CREATE TABLE IF NOT EXISTS jobs (mac TEXT PRIMARY KEY, data BLOB, kind INTEGER, state TEXT)");
                s.execute("CREATE TABLE IF NOT EXISTS settings (mac TEXT PRIMARY KEY, alias TEXT DEFAULT '', interval INTEGER DEFAULT 1)");
                s.execute("CREATE TABLE IF NOT EXISTS previews (mac TEXT PRIMARY KEY, current BLOB, pending BLOB)");
                s.execute("""
                        CREATE TABLE IF NOT EXISTS radio_settings (
                          singleton INTEGER PRIMARY KEY CHECK(singleton=1), profile TEXT NOT NULL,
                          port TEXT, channel INTEGER NOT NULL, baudrate INTEGER NOT NULL,
                          rtscts INTEGER NOT NULL, xonxoff INTEGER NOT NULL, enabled INTEGER NOT NULL)
                        """);
            }
            return null;
        });
    }

    public Optional<RadioSettings> loadRadioSettings() {
        return execute(connection -> {
            try (var s = prepare(connection, "SELECT * FROM radio_settings WHERE singleton=1");
                 var rows = s.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new RadioSettings(rows.getString("profile"), rows.getString("port"),
                        rows.getInt("channel"), rows.getInt("baudrate"), rows.getBoolean("rtscts"),
                        rows.getBoolean("xonxoff"), rows.getBoolean("enabled")));
            }
        });
    }

    public void saveRadioSettings(RadioSettings settings) {
        execute(connection -> {
            update(connection, """
                    INSERT INTO radio_settings(singleton,profile,port,channel,baudrate,rtscts,xonxoff,enabled)
                    VALUES(1,?,?,?,?,?,?,?) ON CONFLICT(singleton) DO UPDATE SET
                    profile=excluded.profile,port=excluded.port,channel=excluded.channel,
                    baudrate=excluded.baudrate,rtscts=excluded.rtscts,xonxoff=excluded.xonxoff,
                    enabled=excluded.enabled
                    """, settings.profile(), settings.port(), settings.channel(), settings.baudrate(),
                    settings.rtscts(), settings.xonxoff(), settings.enabled());
            return null;
        });
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... args) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        } catch (SQLException e) {
            statement.close();
            throw e;
        }
    }

    private static void update(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, args)) { statement.executeUpdate(); }
    }

    private static Integer nullableInt(ResultSet rows, String column) throws SQLException {
        int value = rows.getInt(column);
        return rows.wasNull() ? null : value;
    }

    private static Tag tag(ResultSet rows) throws SQLException {
        return new Tag(rows.getString("mac"), nullableInt(rows, "hw"), nullableInt(rows, "battery"),
                nullableInt(rows, "temperature"), nullableInt(rows, "firmware"), nullableInt(rows, "rssi"),
                nullableInt(rows, "lqi"), rows.getDouble("last_seen"), rows.getString("image_state"),
                rows.getString("alias"), rows.getInt("interval"));
    }

    public List<Tag> listTags() {
        return execute(connection -> {
            try (var s = prepare(connection, TAG_QUERY + " ORDER BY mac"); var rows = s.executeQuery()) {
                List<Tag> tags = new ArrayList<>();
                while (rows.next()) tags.add(tag(rows));
                return tags;
            }
        });
    }

    public Optional<Tag> getTag(String mac) {
        return execute(connection -> {
            try (var s = prepare(connection, TAG_QUERY + " WHERE tags.mac=?", mac); var rows = s.executeQuery()) {
                return rows.next() ? Optional.of(tag(rows)) : Optional.empty();
            }
        });
    }

    public void recordCheckIn(Packet packet, double observedAt, Payloads.CheckIn telemetry) {
        transaction(connection -> {
            update(connection, """
                    INSERT INTO tags(mac,rssi,lqi,last_seen) VALUES(?,?,?,?)
                    ON CONFLICT(mac) DO UPDATE SET rssi=excluded.rssi,lqi=excluded.lqi,last_seen=excluded.last_seen
                    """, packet.mac(), packet.rssi(), packet.lqi(), observedAt);
            if (telemetry != null) update(connection,
                    "UPDATE tags SET hw=?,battery=?,temperature=?,firmware=? WHERE mac=?",
                    telemetry.hardware(), telemetry.battery(), telemetry.temperature(), telemetry.firmware(), packet.mac());
            return null;
        });
    }

    public Map<String, TagSettings> loadSettings() {
        return execute(connection -> {
            Map<String, TagSettings> settings = new HashMap<>();
            try (var s = prepare(connection, "SELECT mac,alias,interval FROM settings"); var rows = s.executeQuery()) {
                while (rows.next()) settings.put(rows.getString(1), new TagSettings(rows.getString(2), rows.getInt(3)));
            }
            return settings;
        });
    }

    public void saveSettings(String mac, TagSettings settings) {
        execute(connection -> {
            update(connection, """
                    INSERT INTO settings(mac,alias,interval) VALUES(?,?,?)
                    ON CONFLICT(mac) DO UPDATE SET alias=excluded.alias,interval=excluded.interval
                    """, mac, settings.alias(), settings.interval());
            return null;
        });
    }

    public Map<String, ImageJob> pendingJobs() {
        return execute(connection -> {
            Map<String, ImageJob> jobs = new HashMap<>();
            try (var s = prepare(connection, "SELECT mac,data,kind FROM jobs WHERE state='pending'"); var rows = s.executeQuery()) {
                while (rows.next()) jobs.put(rows.getString(1), new ImageJob(rows.getBytes(2), rows.getInt(3)));
            }
            return jobs;
        });
    }

    public void saveImage(String mac, ImageJob job, byte[] preview) {
        transaction(connection -> {
            update(connection, """
                    INSERT INTO previews(mac,pending) VALUES(?,?)
                    ON CONFLICT(mac) DO UPDATE SET pending=excluded.pending
                    """, mac, preview);
            update(connection, """
                    INSERT INTO jobs(mac,data,kind,state) VALUES(?,?,?,'pending')
                    ON CONFLICT(mac) DO UPDATE SET data=excluded.data,kind=excluded.kind,state='pending'
                    """, mac, job.data(), job.kind());
            return null;
        });
    }

    public boolean completeImage(String mac, byte[] expectedVersion) {
        return transaction(connection -> {
            byte[] data = readBlob(connection, "SELECT data FROM jobs WHERE mac=? AND state='pending'", mac);
            if (data == null || !Arrays.equals(Payloads.version(data), expectedVersion)) return false;
            update(connection, "UPDATE jobs SET state='complete' WHERE mac=?", mac);
            update(connection, "UPDATE previews SET current=pending,pending=NULL WHERE mac=?", mac);
            return true;
        });
    }

    private static byte[] readBlob(Connection connection, String sql, String mac) throws SQLException {
        try (var s = prepare(connection, sql, mac); var rows = s.executeQuery()) {
            return rows.next() ? rows.getBytes(1) : null;
        }
    }

    public byte[] preview(String mac, String state) {
        String sql = switch (state) {
            case "current" -> "SELECT current FROM previews WHERE mac=?";
            case "pending" -> "SELECT pending FROM previews WHERE mac=?";
            default -> null;
        };
        return sql == null ? null : execute(connection -> readBlob(connection, sql, mac));
    }

    public byte[] completedImage(String mac) {
        return execute(connection -> readBlob(connection, "SELECT data FROM jobs WHERE mac=? AND state='complete'", mac));
    }
}
