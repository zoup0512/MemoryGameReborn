package com.cube.memorygames.api.online;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.cube.memorygames.api.online.OnlineMessages.AuthOk;
import com.cube.memorygames.api.online.OnlineMessages.DailyBoard;
import com.cube.memorygames.api.online.OnlineMessages.DailyScores;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.memory.brain.training.games.R;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** First attempts are local until acknowledged by the authenticated daily board. */
public final class DailyRanking {
    private static final String PREFS = "daily_ranking";
    private static final String UNBOUND = "new-guest-";
    private static final Gson JSON = new Gson();
    private static Request active;
    private static boolean localOnly;

    private DailyRanking() { }

    /** Load the encrypted identity on the account worker, including on a cold offline start. */
    public static void prepare(Activity activity, Runnable ready) {
        AccountManager.get(activity).cachedProfile(new AccountManager.Callback<AccountManager.UserProfile>() {
            @Override public void onSuccess(AccountManager.UserProfile ignored) {
                localOnly = false;
                if (!activity.isDestroyed() && !activity.isFinishing()) ready.run();
            }

            @Override public void onError(String message) {
                localOnly = true;
                if (!activity.isDestroyed() && !activity.isFinishing()) {
                    Toast.makeText(activity, R.string.daily_rank_identity_error, Toast.LENGTH_LONG).show();
                    ready.run();
                }
            }
        });
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String namespace(String origin, long id) {
        String source = origin + "/" + id;
        return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** A guest can finish the first game before its first network connection. */
    public static String playerKey(Context context) {
        if (localOnly) return "offline";
        AccountManager.UserProfile user = AccountManager.get(context).profile();
        try {
            String origin = OnlineConfig.origin(OnlineConfig.getEndpoint(context));
            long id = user == null ? OnlineIdentity.getUserId(context) : user.userId;
            SharedPreferences store = prefs(context);
            String unbound = UNBOUND + namespace(origin, 0);
            String key = id > 0 ? namespace(origin, id) : unbound;
            String existing = store.getString(key, null);
            if (existing != null) return existing;

            String alias = null;
            if (id > 0 && (user == null || user.isGuest())) {
                alias = store.getString(unbound, null);
            }
            if (alias == null) alias = UUID.randomUUID().toString();
            SharedPreferences.Editor edit = store.edit().putString(key, alias);
            if (id > 0) edit.remove(unbound);
            edit.apply();
            return alias;
        } catch (IllegalStateException unavailable) {
            return "offline";
        }
    }

    static void onAccountChange(Context context) {
        if (active != null) active.finish(null, R.string.daily_rank_identity_error);
        if (context == null) return;
        localOnly = false;
        // An explicit login must never inherit an unregistered guest attempt.
        SharedPreferences store = prefs(context);
        SharedPreferences.Editor edit = store.edit();
        for (String key : store.getAll().keySet()) {
            if (key.startsWith(UNBOUND)) edit.remove(key);
        }
        edit.apply();
    }

    public static void submit(Activity activity, String day, int memory, int schulte, int colors) {
        String key = playerKey(activity);
        SharedPreferences store = prefs(activity);
        if (!day.equals(store.getString("day-" + key, null))) {
            DailyScores scores = new DailyScores();
            scores.memory = memory;
            scores.schulte = schulte;
            scores.colors = colors;
            scores.total = memory + schulte + colors;
            store.edit().putString("day-" + key, day).putInt("total-" + key, scores.total)
                    .putString("pending-" + key, JSON.toJson(scores)).apply();
        }
        request(activity, day, null);
    }

    public static void show(Activity activity, String day) {
        new DailyBoardDialog(activity, day).show();
    }

    public static int firstTotal(Context context, String day) {
        String key = playerKey(context);
        SharedPreferences store = prefs(context);
        return day.equals(store.getString("day-" + key, null))
                ? store.getInt("total-" + key, -1) : -1;
    }

    static void request(Activity activity, String day, DailyBoardDialog dialog) {
        String key = playerKey(activity);
        SharedPreferences store = prefs(activity);
        String pending = day.equals(store.getString("day-" + key, null))
                ? store.getString("pending-" + key, null) : null;
        if (active != null && active.key.equals(key) && active.day.equals(day)
                && (pending == null || active.scores != null)) {
            if (dialog != null) active.dialog = dialog;
            return;
        }
        if (active != null) active.finish(null, R.string.online_top_error);
        active = new Request(activity.getApplicationContext(), key, day, dialog);
        try {
            if (pending != null) active.scores = JSON.fromJson(pending, DailyScores.class);
        } catch (RuntimeException corrupt) {
            store.edit().remove("pending-" + key).apply();
        }
        active.start();
    }

    static void detach(DailyBoardDialog dialog) {
        if (active != null && active.dialog == dialog) active.dialog = null;
    }

    /** Daily errors, including late responses, must not cancel an unrelated match search. */
    static boolean receive(String type, String json) {
        String rid;
        try {
            JsonObject frame = JSON.fromJson(json, JsonObject.class);
            rid = frame.has("rid") && !frame.get("rid").isJsonNull() ? frame.get("rid").getAsString() : null;
        } catch (RuntimeException malformed) {
            return OnlineMessages.T_DAILY_BOARD.equals(type);
        }
        boolean error = OnlineMessages.T_ERROR.equals(type);
        if (rid == null || !rid.startsWith("daily-")) return !error;
        if (active == null || !rid.equals(active.rid)) return true;
        if (error) {
            OnlineMessages.ErrorMsg err = OnlineMessages.payloadOf(json, OnlineMessages.ErrorMsg.class);
            active.finish(null, err != null && err.code == 400
                    ? R.string.daily_rank_invalid : R.string.online_top_error);
            return err == null || err.code != 401;
        }
        DailyBoard board = OnlineMessages.payloadOf(json, DailyBoard.class);
        if (board == null || !active.day.equals(board.day) || board.total == null
                || board.memory == null || board.schulte == null || board.colors == null
                || (active.scores != null && board.mine == null)) {
            active.finish(null, R.string.online_top_error);
        } else {
            active.finish(board, 0);
        }
        return true;
    }

    private static final class Request {
        final Context context;
        final String key;
        final String day;
        final String rid = "daily-" + UUID.randomUUID();
        final Handler handler = new Handler(Looper.getMainLooper());
        final OnlineSession session = OnlineSession.get();
        DailyBoardDialog dialog;
        DailyScores scores;

        Request(Context context, String key, String day, DailyBoardDialog dialog) {
            this.context = context;
            this.key = key;
            this.day = day;
            this.dialog = dialog;
        }

        void start() {
            if ("offline".equals(key) || !session.canAutoConnect() || session.requiresAccountLogin()) {
                finish(null, R.string.daily_rank_identity_error);
                return;
            }
            if (!session.canChangeAccount()) {
                finish(null, R.string.daily_rank_busy);
                return;
            }
            handler.postDelayed(() -> finish(null, R.string.online_top_error), 10000L);
            if (session.getState() == OnlineSession.STATE_DISCONNECTED) session.connect();
            sendWhenReady();
        }

        void sendWhenReady() {
            int state = session.getState();
            if (state == OnlineSession.STATE_CONNECTING || state == OnlineSession.STATE_AUTHORIZING) {
                handler.postDelayed(this::sendWhenReady, 250L);
                return;
            }
            AuthOk profile = session.getLastProfile();
            if (state != OnlineSession.STATE_IDLE || profile == null) {
                finish(null, R.string.online_top_error);
            } else if (!profile.dailyRanking) {
                finish(null, R.string.daily_rank_unavailable);
            } else if (!key.equals(playerKey(context)) || !sendForLocalOwner()) {
                finish(null, R.string.daily_rank_identity_error);
            }
        }

        private boolean sendForLocalOwner() {
            AccountManager.UserProfile user = AccountManager.get(context).profile();
            try {
                long owner = user != null ? user.userId : OnlineIdentity.getUserId(context);
                return session.sendDaily(owner, day, scores, rid);
            } catch (IllegalStateException unavailable) {
                return false;
            }
        }

        void finish(DailyBoard board, int error) {
            if (active != this) return;
            handler.removeCallbacksAndMessages(null);
            active = null;
            boolean sameUser = key.equals(playerKey(context));
            if (board != null && sameUser && board.mine != null) {
                SharedPreferences store = prefs(context);
                store.edit().putString("day-" + key, day).putInt("total-" + key, board.mine.total)
                        .remove("pending-" + key).apply();
            }
            if (!sameUser) {
                if (dialog != null) dialog.render(null, R.string.daily_rank_identity_error, false);
                return;
            }
            if (dialog != null) {
                dialog.render(board, error, scores != null);
            } else if (scores != null && board == null) {
                Toast.makeText(context, R.string.daily_rank_pending, Toast.LENGTH_LONG).show();
            }
        }
    }
}
