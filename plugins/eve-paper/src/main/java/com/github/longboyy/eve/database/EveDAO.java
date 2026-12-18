package com.github.longboyy.eve.database;

import com.github.longboyy.eve.model.Relay;
import com.github.longboyy.eve.model.RelayType;
import com.untamedears.jukealert.JukeAlert;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.namelayer.GroupManager;
import vg.civcraft.mc.namelayer.group.Group;
import vg.civcraft.mc.civmodcore.dao.ManagedDatasource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

public class EveDAO extends ManagedDAO {

    private static final String LOAD_ALL_RELAYS = "SELECT * FROM relays;";
    private static final String INSERT_NEW_RELAY = "INSERT INTO relays(group_id, guild_id, channel_id, relay_type, creator_uuid) VALUES(?, ?, ?, ?, ?);";
    private static final String REMOVE_RELAY = "DELETE FROM relays WHERE id = ?;";
    private static final String SELECT_RELAYS_WITHOUT_CREATOR = "SELECT id, group_id FROM relays WHERE creator_uuid IS NULL;";
    private static final String SET_RELAY_CREATOR = "UPDATE relays SET creator_uuid = ? WHERE id = ?;";

    public EveDAO(ManagedDatasource db){
        super(db);
    }

    @Override
    public void registerMigrations() {
        this.db.registerMigration(1, false, """
            CREATE TABLE IF NOT EXISTS relays (
            id INT AUTO_INCREMENT NOT NULL,
            group_id INT NOT NULL,
            channel_id VARCHAR(20) NOT NULL,
            guild_id VARCHAR(20) NOT NULL,
            config_id INT DEFAULT -1,
            PRIMARY KEY (id));
            """);
        // Existing relays predate chat relays, so they are all snitch relays.
        this.db.registerMigration(2, false, """
            ALTER TABLE relays ADD COLUMN relay_type VARCHAR(16) NOT NULL DEFAULT 'SNITCH';
            """);
        // Nullable: the creator of relays made before this migration is unknown.
        this.db.registerMigration(3, false, """
            ALTER TABLE relays ADD COLUMN creator_uuid VARCHAR(36) NULL;
            """);
        // Relays made before creators were recorded are attributed to their group's owner.
        this.db.registerMigration(4, false, this::backfillCreatorsFromGroupOwners);
    }

    /**
     * Sets each relay with no creator to its group's current owner. Relays whose group no longer exists keep no creator.
     */
    private boolean backfillCreatorsFromGroupOwners(){
        List<int[]> relays = executeQuery(SELECT_RELAYS_WITHOUT_CREATOR, rs -> new int[]{rs.getInt("id"), rs.getInt("group_id")});
        if(relays == null) return false;

        int updated = 0;
        try (Connection conn = this.db.getConnection();
             PreparedStatement ps = conn.prepareStatement(SET_RELAY_CREATOR)) {
            for(int[] relay : relays){
                Group group = GroupManager.getGroup(relay[1]);
                if(group == null || group.getOwner() == null){
                    this.logger.warning("Relay " + relay[0] + " belongs to missing group " + relay[1] + ", leaving its creator unknown");
                    continue;
                }
                ps.setString(1, group.getOwner().toString());
                ps.setInt(2, relay[0]);
                ps.addBatch();
                updated++;
            }
            ps.executeBatch();
        } catch (SQLException ex) {
            this.logger.log(Level.WARNING, "Failed to backfill relay creators", ex);
            return false;
        }
        this.logger.info("Set the creator of " + updated + " existing relay(s) to their group's owner");
        return true;
    }

    public @Nullable List<Relay> loadRelays(){
        return executeQuery(LOAD_ALL_RELAYS, rs -> new Relay(
            rs.getInt("group_id"),
            rs.getString("guild_id"),
            rs.getString("channel_id"),
            rs.getInt("id"),
            RelayType.fromString(rs.getString("relay_type")),
            parseUuid(rs.getString("creator_uuid"))
        ));
    }

    public @Nullable Relay insertRelay(int groupId, String guildId, String channelId, RelayType type, UUID creator){
        return executeInsert(INSERT_NEW_RELAY, stmt -> {
            stmt.setInt(1, groupId);
            stmt.setString(2, guildId);
            stmt.setString(3, channelId);
            stmt.setString(4, type.name());
            stmt.setString(5, creator.toString());
        }, rs -> new Relay(groupId, guildId, channelId, rs.getInt(1), type, creator));
    }

    public boolean removeRelay(int id){
        return executeUpdate(REMOVE_RELAY, stmt -> stmt.setInt(1, id));
    }

    private @Nullable UUID parseUuid(@Nullable String value){
        if(value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            this.logger.warning("Invalid relay creator UUID in database: " + value);
            return null;
        }
    }

    private <T> @Nullable List<T> executeQuery(String sql, ResultSetMapper<T> mapper) {
        List<T> results = new ArrayList<>();
        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                results.add(mapper.map(rs));
            }
        } catch (SQLException ex) {
            logger.log(Level.WARNING, "Error executing query: " + sql, ex);
            return null;
        }
        return results;
    }

    private <T> @Nullable T executeInsert(String sql, PreparedStatementSetter setter, ResultSetMapper<T> keyMapper) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setter.set(ps);
            ps.executeUpdate();

            ResultSet keys = ps.getGeneratedKeys();
            if (keys.next()) {
                return keyMapper.map(keys);
            }
        } catch (SQLException ex) {
            logger.log(Level.WARNING, "Error executing insert: " + sql, ex);
        }
        return null;
    }

    private boolean executeUpdate(String sql, PreparedStatementSetter setter) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setter.set(ps);
            ps.executeUpdate();
        } catch (SQLException ex) {
            logger.log(Level.WARNING, "Error executing update: " + sql, ex);
            return false;
        }
        return true;
    }

    @FunctionalInterface
    interface ResultSetMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    interface PreparedStatementSetter {
        void set(PreparedStatement ps) throws SQLException;
    }

}
