package com.memorygames.pk.protocol;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * Wire codec for the envelope {"v":1,"t":"<type>","d":{...}}.
 *
 * Payload classes use public fields only; the client (gson, field-based)
 * and this mapper therefore agree on the wire format without annotations.
 */
public final class ProtocolCodec {

    public static final int VERSION = 1;

    public static final String T_REGISTER = "register";
    public static final String T_AUTH = "auth";
    public static final String T_RESUME = "resume";
    public static final String T_MATCH_JOIN = "match_join";
    public static final String T_BOT_MATCH_REQUEST = "bot_match_request";
    public static final String T_MATCH_CANCEL = "match_cancel";
    public static final String T_LEVEL_WIN = "level_win";
    public static final String T_ROUND_COMPLETE = "round_complete";
    public static final String T_RESIGN = "resign";
    /** Seat release receipt; settlement may still be pending. */
    public static final String T_RESIGN_ACK = "resign_ack";
    public static final String T_ROOM_CREATE = "room_create";
    public static final String T_ROOM_JOIN = "room_join";
    public static final String T_ROOM_CANCEL = "room_cancel";
    public static final String T_MATCH_START = "match_start";
    public static final String T_ROUND_READY = "round_ready";
    public static final String T_TOP_REQUEST = "top_request";
    public static final String T_DAILY_SUBMIT = "daily_submit";
    public static final String T_DAILY_RANKING = "daily_ranking";
    public static final String T_DAILY_BOARD = "daily_board";
    public static final String T_ROOM_CREATED = "room_created";
    public static final String T_HISTORY_REQUEST = "history_request";
    public static final String T_HISTORY_RESPONSE = "history_response";
    public static final String T_PING = "ping";

    public static final String T_PARTY_CREATE = "party_create";
    public static final String T_PARTY_JOIN = "party_join";
    public static final String T_PARTY_CONFIG = "party_config";
    public static final String T_PARTY_READY = "party_ready";
    public static final String T_PARTY_START = "party_start";
    public static final String T_PARTY_TRANSFER = "party_transfer";
    public static final String T_PARTY_KICK = "party_kick";
    public static final String T_PARTY_LEAVE = "party_leave";
    public static final String T_PARTY_SYNC = "party_sync";
    public static final String T_PARTY_ROUND_READY = "party_round_ready";
    public static final String T_PARTY_LEVEL = "party_level";
    public static final String T_PARTY_COMPLETE = "party_complete";
    public static final String T_PARTY_RETURN = "party_return";
    public static final String T_PARTY_HISTORY = "party_history";
    public static final String T_PARTY_STATE = "party_state";
    public static final String T_PARTY_LEFT = "party_left";

    public static final String T_AUTH_OK = "auth_ok";
    public static final String T_SESSION_REPLACED = "session_replaced";
    /** Immediate receipt for a match_join (client search watchdog). */
    public static final String T_MATCH_QUEUED = "match_queued";
    public static final String T_MATCH_FOUND = "match_found";
    public static final String T_MATCH_CANCELLED = "match_cancelled";
    public static final String T_ROUND_START = "round_start";
    public static final String T_OPPONENT_SCORE = "opponent_score";
    public static final String T_ROUND_END = "round_end";
    public static final String T_MATCH_END = "match_end";
    public static final String T_OPPONENT_START = "opponent_start";
    public static final String T_OPPONENT_DISCONNECTED = "opponent_disconnected";
    public static final String T_OPPONENT_RECONNECTED = "opponent_reconnected";
    public static final String T_TOP_RESPONSE = "top_response";
    public static final String T_PONG = "pong";
    public static final String T_ERROR = "error";

    /** Match modes (MatchFound.mode / MatchRecord.mode). */
    public static final String MODE_RANKED = "RANKED";
    public static final String MODE_FRIEND = "FRIEND";
    public static final String MODE_FRIEND_PARTY = "FRIEND_PARTY";
    /** Explicit play-vs-bot practice duel: no entry fee, no ELO, capped coins. */
    public static final String MODE_PRACTICE = "PRACTICE";

    /** Match settlement results. */
    public static final String RESULT_WIN = "W";
    public static final String RESULT_LOSE = "L";
    public static final String RESULT_DRAW = "D";

    /** Stable machine error codes (ErrorMsg.code). */
    public static final int ERR_BAD_FRAME = 400;
    public static final int ERR_UNSUPPORTED_VERSION = 400;
    public static final int ERR_UNKNOWN_TYPE = 405;
    public static final int ERR_NOT_AUTHENTICATED = 401;
    public static final int ERR_FORBIDDEN = 403;
    public static final int ERR_NOT_FOUND = 404;
    public static final int ERR_STATE_CONFLICT = 409;
    public static final int ERR_PAYMENT_REQUIRED = 402;
    public static final int ERR_RATE_LIMITED = 429;
    public static final int ERR_UNAVAILABLE = 503;

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);

    private ProtocolCodec() {
    }

    // -------------------------------------------------------------- DTOs

    public static class Envelope {
        public int v;
        public String t;
        public Object d;
        /**
         * Optional request correlation id (P2-7): commands may carry one and
         * immediate replies echo it verbatim, letting clients match retries
         * to responses safely. Absent on server-initiated frames.
         */
        public String rid;
    }

    public static class Register {
        public String uuid;
        public String nickname;
        public int balance;
    }

    public static class Auth {
        public String token;
    }

    /** Optional matchId keeps legacy empty resign commands compatible. */
    public static class Resign {
        public String matchId;
    }

    /** Match-scoped control receipt (resign_ack / room match_cancelled). */
    public static class MatchRef {
        public String matchId;
    }

    public static class LevelWin {
        public int round;
        public int level;
        public int score;
    }

    public static class MatchStart {
        public boolean prepareRounds;
    }

    public static class RoundReady {
        public String matchId;
        public int round;
    }

    public static class RoundComplete {
        public int round;
        public int score;
    }

    /** BotMatchRequest: the client picks a difficulty tier by id. */
    public static class BotMatchRequest {
        public String difficulty;
    }

    /** All-time non-voided match counts from the user's perspective. */
    public static class MatchStats {
        public long wins;
        public long losses;
        public long draws;
    }

    public static class OpponentInfo {
        public long userId;
        public String nickname;
        public int elo;
        public int rank;
        public boolean isBot;
        /** Practice bots only: the difficulty tier id (e.g. "BRONZE"). */
        public String tier;
        /** Legacy aggregate record for the pre-match statistics board. */
        public int wins;
        public int losses;
        public int draws;
        /** Authoritative all-time buckets keyed RANKED, PRACTICE and FRIEND. */
        public Map<String, MatchStats> modeStats;
    }

    public static class RoundDesc {
        public String gameId;
        public int durationMs;
        public long seed;
    }

    public static class MatchFound {
        public String matchId;
        /** RANKED (random matchmaking), FRIEND (room code) or PRACTICE (vs bot). */
        public String mode;
        public OpponentInfo opponent;
        public RoundDesc[] rounds;
    }

    public static class RoundStart {
        /** Negotiated practice-only preparation; neither clock nor bot runs yet. */
        public boolean preparing;
        public String matchId;
        public int round;
        public String gameId;
        public int durationMs;
        public long serverNow;
    }

    public static class OpponentScore {
        public String matchId;
        public int round;
        public int score;
    }

    public static class RoundEnd {
        public String matchId;
        public int round;
        public int myScore;
        public int oppScore;
        /** Optional for wire compatibility; epoch milliseconds, 0 on the final round. */
        public Long nextRoundStartsAt;
        /** Server epoch milliseconds at this send (refreshed on reconnect). */
        public Long serverNow;
        /** Omitted when there is no next round. */
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        public String nextGameId;
    }

    /** result: "W" win, "L" loss, "D" draw. */
    public static class MatchEnd {
        public String matchId;
        public String mode;
        public String result;
        public int myScore;
        public int oppScore;
        public int eloDelta;
        public int elo;
        public int coinDelta;
        public int balance;
        /** Practice only: consecutive vs-bot wins after this settlement. */
        public int practiceStreak;
        /** Season record after settlement for instant profile refresh. */
        public int myWins;
        public int myLosses;
        public int myDraws;
        /** Full authoritative snapshot including this settlement, not a delta. */
        public Map<String, MatchStats> modeStats;
        /** Per-round scores feeding the results list board. */
        public RoundScore[] rounds;
    }

    /** Origin's UserConfirmedGameEvent: both START presses are in. */
    public static class OpponentStart {
        public String matchId;
    }

    public static class RoundScore {
        public int me;
        public int opp;
    }

    public static class TopEntry {
        public long userId;
        public int rank;
        public String nickname;
        public int elo;
        public boolean online;
    }

    public static class TopResponse {
        public TopEntry[] entries;
    }

    public record DailyEntry(int rank, String nickname, int score) { }
    public record DailyScore(int total, int memory, int schulte, int colors) { }
    public record DailyBoard(String day, List<DailyEntry> total, List<DailyEntry> memory,
                             List<DailyEntry> schulte, List<DailyEntry> colors, DailyScore mine) { }

    public static class AuthOk {
        public boolean dailyRanking;
        public String token;
        public String accountType;
        public String avatarValue;
        /** Runtime economy snapshot so clients gate/mirror with live values. */
        public int entryFee;
        public int winCoins;
        public int drawCoins;
        public long userId;
        public String nickname;
        public int elo;
        public int rank;
        public int wins;
        public int losses;
        public int draws;
        /** Authoritative all-time buckets keyed RANKED, PRACTICE and FRIEND. */
        public Map<String, MatchStats> modeStats;
        public int balance;
        public int seasonIndex;
        public long seasonEndsAt;
        /** Consecutive practice (vs-bot) wins, for the difficulty card. */
        public int practiceStreak;
        /** Live difficulty tiers so the card mirrors admin hot config. */
        public PracticeTier[] practiceTiers;
    }

    /** One practice difficulty tier as seen by the client's picker card. */
    public static class PracticeTier {
        public String id;
        public int elo;
        public int winCoins;
    }

    public static class RoomJoin {
        public String code;
    }

    public static class RoomCreated {
        public String code;
    }

    /** Optional exact mode filter; absent, null or empty preserves all-mode history. */
    public static class HistoryRequest {
        public String mode;
    }

    public static class HistoryEntry {
        public String matchId;
        public long opponentUserId;
        public long ts;
        public String opponent;
        public String mode;
        public String result;
        public int myScore;
        public int oppScore;
        public boolean vsBot;
    }

    public static class HistoryResponse {
        public HistoryEntry[] matches;
    }

    public static class ErrorMsg {
        public int code;
        public String message;
    }

    // ------------------------------------------------------------ helpers

    public static Envelope parse(String json) {
        try {
            Envelope envelope = MAPPER.readValue(json, Envelope.class);
            return envelope.t == null ? null : envelope;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public static <T> T convert(Object raw, Class<T> type) {
        return MAPPER.convertValue(raw, type);
    }

    public static String encode(String type, Object data) {
        return encode(type, data, null);
    }

    /** Same as {@link #encode(String, Object)} but echoing a request id. */
    public static String encode(String type, Object data, String rid) {
        String body;
        if (data == null || data.getClass() == Object.class) {
            // Empty payloads (match_join, resign, ...) carry no fields; a bare
            // java.lang.Object has nothing for Jackson to reflect on.
            body = "{}";
        } else {
            try {
                body = MAPPER.writeValueAsString(data);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("unencodable frame", e);
            }
        }
        StringBuilder frame = new StringBuilder(64 + body.length());
        frame.append("{\"v\":").append(VERSION)
                .append(",\"t\":\"").append(type).append("\",\"d\":").append(body);
        if (rid != null && !rid.isEmpty()) {
            frame.append(",\"rid\":").append(quote(rid));
        }
        return frame.append("}").toString();
    }

    private static String quote(String raw) {
        try {
            return MAPPER.writeValueAsString(raw);
        } catch (JsonProcessingException e) {
            return "\"?\"";
        }
    }
}
