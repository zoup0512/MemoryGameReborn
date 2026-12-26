package com.memorygames.pk;

import com.memorygames.pk.daily.DailyRankingService;
import com.memorygames.pk.protocol.ProtocolCodec;
import com.memorygames.pk.protocol.ProtocolCodec.DailyBoard;
import com.memorygames.pk.protocol.ProtocolCodec.DailyEntry;
import com.memorygames.pk.protocol.ProtocolCodec.DailyScore;
import com.memorygames.pk.user.UserAccount;
import com.memorygames.pk.user.UserRepository;
import com.memorygames.pk.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

@Import(PassingNicknameTestConfig.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:daily-ranking;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "logging.file.name=build/daily-ranking-test.log"
})
@ActiveProfiles("test")
@Timeout(30)
class DailyRankingIntegrationTest {
    @Autowired UserService users;
    @Autowired UserRepository accounts;
    @Autowired DailyRankingService rankings;
    @Autowired JdbcTemplate db;
    @LocalServerPort int port;
    String today;

    @BeforeEach
    void prepare() {
        db.update("delete from pk_daily_score");
        today = LocalDate.now(ZoneOffset.ofHours(8)).toString();
    }

    @Test
    void socketUsesAuthenticatedOwnerAndKeepsTheFirstValidResult() throws Exception {
        UserAccount player = user();
        UserAccount other = user();
        TestWsClient client = new TestWsClient(URI.create("ws://localhost:" + port + "/ws"));
        client.connect();
        try {
            client.send("daily_ranking", Map.of("day", today));
            assertEquals(401, client.await("error", 5000).as(ProtocolCodec.ErrorMsg.class).code);
            client.send("auth", Map.of("token", player.token));
            assertTrue(client.await("auth_ok", 5000).as(ProtocolCodec.AuthOk.class).dailyRanking);

            client.send("daily_ranking", Map.of("day", today));
            assertNull(client.await("daily_board", 5000).as(DailyBoard.class).mine());
            for (Object payload : List.of(Map.of("day", "2000-01-01", "memory", 0, "schulte", 0, "colors", 0),
                    Map.of("day", today), score(-20, 0, 0), score(60, 23, 0),
                    score(60, 100, 110), score(60, 100, 10.5))) {
                client.sendRaw(ProtocolCodec.encode("daily_submit", payload, "bad"));
                TestWsClient.Frame error = client.await("error", 5000);
                assertEquals("bad", error.rid);
                assertEquals(400, error.as(ProtocolCodec.ErrorMsg.class).code);
            }
            client.sendRaw(ProtocolCodec.encode("daily_submit", Map.of("day", today, "memory", 60,
                    "schulte", 92, "colors", 70, "total", 300, "userId", other.id), "first"));
            TestWsClient.Frame frame = client.await("daily_board", 5000);
            assertEquals("first", frame.rid);
            DailyBoard first = frame.as(DailyBoard.class);
            assertEquals(today, first.day());
            assertEquals(new DailyScore(222, 60, 92, 70), first.mine());
            assertEquals(List.of(new DailyEntry(1, player.nickname, 222)), first.total());
            client.send("daily_submit", score(100, 100, 100));
            assertEquals(first, client.await("daily_board", 5000).as(DailyBoard.class));
            assertNull(rankings.board(other.id, Map.of("day", today), false).mine());
            UserAccount unchanged = accounts.findById(player.id).orElseThrow();
            assertEquals(player.balance, unchanged.balance);
            assertEquals(player.elo, unchanged.elo);
        } finally {
            client.close();
        }
    }

    @Test
    void concurrentSubmissionsBothSeeTheSameWholeResult() throws Exception {
        UserAccount player = user();
        var pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var left = pool.submit(() -> {
                start.await();
                return rankings.board(player.id, score(100, 0, 0), true);
            });
            var right = pool.submit(() -> {
                start.await();
                return rankings.board(player.id, score(0, 85, 90), true);
            });
            start.countDown();
            DailyBoard board = left.get();
            assertEquals(board, right.get());
            assertTrue(List.of(new DailyScore(100, 100, 0, 0), new DailyScore(175, 0, 85, 90))
                    .contains(board.mine()));
            assertEquals(1, board.total().size());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void ranksEachGameSeparatelyAndFiltersHiddenPlayersBeforeLimiting() {
        UserAccount hidden = user();
        rankings.board(hidden.id, score(100, 100, 100), true);
        db.update("update pk_user set banned_until = ? where id = ?", Long.MAX_VALUE, hidden.id);
        UserAccount viewer = user();
        rankings.board(viewer.id, score(0, 0, 0), true);
        rankings.board(user().id, score(100, 0, 0), true);
        rankings.board(user().id, score(60, 95, 70), true);
        rankings.board(user().id, score(60, 90, 100), true);
        for (int i = 0; i < 18; i++) rankings.board(user().id, score(20, 5, 10), true);
        DailyBoard board = rankings.board(viewer.id, Map.of("day", today), false);
        assertEquals(20, board.total().size());
        assertEquals(250, board.total().get(0).score());
        assertEquals(100, board.memory().get(0).score());
        assertEquals(List.of(1, 2, 2, 4), board.memory().stream().limit(4).map(DailyEntry::rank).toList());
        assertEquals(95, board.schulte().get(0).score());
        assertEquals(100, board.colors().get(0).score());
        assertEquals(new DailyScore(0, 0, 0, 0), board.mine());
    }

    private Map<String, Object> score(int memory, int schulte, Number colors) {
        return Map.of("day", today, "memory", memory, "schulte", schulte, "colors", colors);
    }

    private UserAccount user() {
        return users.register(UUID.randomUUID().toString(), "DailyTester");
    }
}
