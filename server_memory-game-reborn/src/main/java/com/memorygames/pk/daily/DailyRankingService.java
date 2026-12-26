package com.memorygames.pk.daily;

import com.memorygames.pk.protocol.ProtocolCodec.DailyBoard;
import com.memorygames.pk.protocol.ProtocolCodec.DailyEntry;
import com.memorygames.pk.protocol.ProtocolCodec.DailyScore;
import com.memorygames.pk.user.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/** Casual leaderboard for the three client-scored daily puzzles. */
@Service
public class DailyRankingService {
    private static final ZoneOffset DAY_ZONE = ZoneOffset.ofHours(8);
    private final JdbcTemplate db;
    private final UserRepository users;

    public DailyRankingService(JdbcTemplate db, UserRepository users) {
        this.db = db;
        this.users = users;
    }

    @Transactional
    public DailyBoard board(long userId, Object payload, boolean submit) {
        Instant now = Instant.now();
        LocalDate day = LocalDate.ofInstant(now, DAY_ZONE);
        if (!(payload instanceof Map<?, ?> data) || !day.toString().equals(data.get("day"))) {
            throw new IllegalArgumentException("expected today's date in UTC+8");
        }
        if (submit) {
            DailyScore score = parseScore(data);
            // Serialize competing submissions even when today's score row does not exist yet.
            users.findByIdForUpdate(userId).orElseThrow();
            db.update("""
                    insert into pk_daily_score(game_day, player_id, memory_score, schulte_score, colors_score, total_score)
                    select ?, ?, ?, ?, ?, ? where not exists
                        (select 1 from pk_daily_score where game_day = ? and player_id = ?)
                    """, day, userId, score.memory(), score.schulte(), score.colors(), score.total(), day, userId);
        }
        DailyScore mine = db.query("""
                select total_score, memory_score, schulte_score, colors_score from pk_daily_score
                where game_day = ? and player_id = ?
                """, rs -> rs.next() ? new DailyScore(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)) : null,
                day, userId);
        long timestamp = now.toEpochMilli();
        return new DailyBoard(day.toString(), top(day, timestamp, "total_score"), top(day, timestamp, "memory_score"),
                top(day, timestamp, "schulte_score"), top(day, timestamp, "colors_score"), mine);
    }

    private static DailyScore parseScore(Map<?, ?> data) {
        // Reject JSON strings, fractions and missing fields before the first attempt is consumed.
        if (!(data.get("memory") instanceof Integer memory) || memory < 0 || memory > 100 || memory % 20 != 0
                || !(data.get("schulte") instanceof Integer schulte) || schulte < 0 || schulte > 100
                || (schulte < 80 && schulte % 5 != 0)
                || !(data.get("colors") instanceof Integer colors) || colors < 0 || colors > 100 || colors % 10 != 0) {
            throw new IllegalArgumentException("invalid daily puzzle scores");
        }
        return new DailyScore(memory + schulte + colors, memory, schulte, colors);
    }

    private List<DailyEntry> top(LocalDate day, long now, String column) {
        // The inner limit bounds ranking work. Player ID breaks display ties only.
        String query = """
                select rank() over (order by score desc), nickname, score from (
                    select d.player_id, u.nickname, d.%s as score from pk_daily_score d
                    join pk_user u on u.id = d.player_id
                    where d.game_day = ? and u.deleted = false and u.delete_requested_at = 0 and u.banned_until <= ?
                    order by score desc, d.player_id limit 20
                ) leaders order by score desc, player_id
                """.formatted(column);
        return db.query(query, (rs, row) -> new DailyEntry(rs.getInt(1), rs.getString(2), rs.getInt(3)), day, now);
    }
}
