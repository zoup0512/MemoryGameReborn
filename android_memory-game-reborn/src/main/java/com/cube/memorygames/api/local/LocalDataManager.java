package com.cube.memorygames.api.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.widget.Toast;
import com.activeandroid.ActiveAndroid;
import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.cube.memorygames.Games;
import com.cube.memorygames.MemoryApplicationModel;
import com.cube.memorygames.api.local.challenge.ChallengeDbGame;
import com.cube.memorygames.api.local.challenge.ChallengeJsonGame;
import com.cube.memorygames.api.local.challenge.ChallengeJsonLevel;
import com.cube.memorygames.api.local.challenge.ChallengeScore;
import com.cube.memorygames.api.local.model.LocalCoinsTransaction;
import com.cube.memorygames.api.local.model.LocalGameSession;
import com.cube.memorygames.api.local.model.LocalGameStats;
import com.cube.memorygames.api.local.model.LocalUser;
import com.cube.memorygames.api.local.model.LocalWorkoutGame;
import com.cube.memorygames.api.local.workout.DayInfo;
import com.cube.memorygames.api.local.workout.DbLevelInfo;
import com.cube.memorygames.api.local.workout.LevelInfo;
import com.cube.memorygames.api.local.workout.WorkoutHistory;

import com.cube.memorygames.model.GameInfo;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.memory.brain.training.games.R;
import com.mopub.volley.DefaultRetryPolicy;
import java.io.IOException;
import java.io.InputStream;
import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class LocalDataManager {
    private static final String PREFIX_IS_PLAYED = "is_played_challenge_";
    private static final String PREF_LEVEL_NUMBER = "challengeLevelNumberNew";
    private static final String PREF_NEED_CHALLENGE_SYNCHRONIZATION = "needChallengeSynchronization";
    private static final String PREF_TRIAL_DAY = "sprintTrialDay";
    private static final String PREF_TRIAL_GAME = "sprintTrialGame";
    public static final String TYPE_BUY_GAME = "UnlockGame-";
    public static final String TYPE_BUY_LEVEL = "BuyLevel";
    public static final String TYPE_FIRST_START = "FirstStart";
    public static final String TYPE_GAME_EARNED = "GameEarned";
    public static final String TYPE_START_ONLINE = "StartOnline";
    // Online PK settlement ledger entries (mirrored from the server, PRD 3.9).
    public static final int ONLINE_ENTRY_FEE = 30;
    public static final int ONLINE_WIN_COINS = 50;
    public static final int ONLINE_DRAW_COINS = 15;
    private List<ChallengeJsonGame> challengeJsonGames;
    private Integer currentLevelNumber;
    private LocalUser localUser = ((LocalUser) new Select().from(LocalUser.class).executeSingle());
    private Double totalChallengeRating;
    private Integer totalChallengeScore;
    private Integer totalChallengeStars;

    public LocalDataManager() {
        if (this.localUser == null) {
            this.localUser = new LocalUser();
            this.localUser.createdAt = new Date();
            this.localUser.updatedAt = new Date();
            this.localUser.save();
            addCoinsTransaction(TYPE_FIRST_START, 60);
            PreferenceManager.getDefaultSharedPreferences(MemoryApplicationModel.getInstance())
                    .edit().putBoolean("guided_intro_pending", true).apply();
        }
        // Debug builds flip the original unlock-all flag so every game in
        // the Sprint list is playable without the unlock purchase.
        if (com.memory.brain.training.games.BuildConfig.DEBUG && !this.localUser.gamesUnlocked) {
            this.localUser.gamesUnlocked = true;
            this.localUser.updatedAt = new Date();
            this.localUser.save();
        }
    }

    public synchronized void addGameSession(Context context, LocalGameSession localGameSession) {
        if (localGameSession.createdAt == null) {
            localGameSession.createdAt = new Date();
        }
        if (localGameSession.updatedAt == null) {
            localGameSession.updatedAt = new Date();
        }
        LocalGameStats localGameStats = (LocalGameStats) new Select().from(LocalGameStats.class).where("game = ?", localGameSession.game).executeSingle();
        if (localGameStats == null) {
            localGameStats = new LocalGameStats();
            localGameStats.game = localGameSession.game;
            localGameStats.avgLevel = 0.0f;
            localGameStats.maxLevel = 0;
        }
        rewardSprint(localGameSession, localGameStats.maxLevel);
        localGameSession.save();
        if (localGameSession.endLevel > localGameStats.maxLevel) {
            localGameStats.maxLevel = localGameSession.endLevel;
        }
        List<LocalGameSession> localGameSessions = new Select().from(LocalGameSession.class).where("game = ?", localGameSession.game).orderBy("createdAt DESC").limit(7).execute();
        float total = 0.0f;
        for (LocalGameSession session : localGameSessions) {
            total += (float) session.endLevel;
        }
        localGameStats.avgLevel = total / ((float) localGameSessions.size());
        localGameStats.save();
        float rating = 0.0f;
        for (LocalGameStats stat : (List<LocalGameStats>) new Select().from(LocalGameStats.class).<LocalGameStats>execute()) {
            rating += stat.avgLevel;
        }
        rating *= 2.0f;
        if (((double) this.localUser.challengeRating) < getTotalChallengeRating(context)) {
            this.localUser.challengeRating = (float) getTotalChallengeRating(context);
        }
        this.localUser.rating = this.localUser.challengeRating + rating;
        this.localUser.save();
    }

    public List<LocalGameSession> getLastGames(String gameId) {
        return new Select().from(LocalGameSession.class).where("game = ?", gameId).orderBy("createdAt DESC").limit(7).execute();
    }

    public Map<String, LocalGameStats> getLocalGameStats() {
        List<LocalGameStats> stats = new Select().from(LocalGameStats.class).execute();
        Map<String, LocalGameStats> result = new HashMap();
        for (LocalGameStats stat : stats) {
            result.put(stat.game, stat);
        }
        return result;
    }

    public void addCoinsTransaction(String item, int amount) {
        addCoinsTransaction(item, amount, null);
    }

    public synchronized void addCoinsTransaction(String item, int amount, String unlockedContent) {
        if (!(item.equals(TYPE_GAME_EARNED) || item.equals(TYPE_BUY_LEVEL))) {
            LocalCoinsTransaction coinsTransaction = new LocalCoinsTransaction();
            coinsTransaction.item = item;
            coinsTransaction.amount = amount;
            coinsTransaction.createdAt = new Date();
            coinsTransaction.updatedAt = new Date();
            if (!TextUtils.isEmpty(unlockedContent)) {
                this.localUser.addUnlockedContent(unlockedContent);
            }
            if (coinsTransaction.save() <= 0) throw new IllegalStateException("Cannot record coin transaction");

        }
        LocalUser localUser = this.localUser;
        localUser.money += amount;
        this.localUser.save();
    }

    public LocalUser getLocalUser() {
        return this.localUser;
    }

    public synchronized boolean buyContinue(LocalGameSession session, int used) {
        if (!CoinRules.canContinue(used, localUser.money)) return false;
        int cost = CoinRules.continueCost(used);
        addCoinsTransaction(TYPE_BUY_LEVEL, -cost);
        session.moneyPaid += cost;
        return true;
    }

    private void rewardSprint(LocalGameSession session, int priorBest) {
        GameInfo game = Games.get().getGameBiId(session.game);
        if (game == null || session.endLevel <= Math.max(priorBest, session.startLevel)) return;
        int earned = 0;
        if (CoinRules.firstClear(priorBest, session.startLevel, session.endLevel)
                && grantOnce("SprintFirst-" + session.game, CoinRules.FIRST_CLEAR)) {
            earned += CoinRules.FIRST_CLEAR;
        }
        List<Integer> levels = Games.get().getTrophyLevels(game);
        for (int tier = 0; tier < levels.size(); tier++) {
            int amount = CoinRules.trophyReward(levels, tier, priorBest, session.endLevel);
            if (amount > 0 && grantOnce("SprintCup-" + session.game + "-" + tier, amount)) {
                earned += amount;
            }
        }
        if (earned > 0) {
            session.moneyEarned += earned;
            showReward(earned == CoinRules.FIRST_CLEAR ? R.string.coins_first_reward : R.string.coins_sprint_reward, earned);
        }
    }

    private void rewardCompletedWorkout(String date) {
        if (grantOnce("Workout-" + date, CoinRules.DAILY_WORKOUT)) {
            showReward(R.string.coins_workout_reward, CoinRules.DAILY_WORKOUT);
        }
    }

    private void showReward(int message, int amount) {
        Context context = MemoryApplicationModel.getInstance();
        Toast.makeText(context, context.getString(message, amount), Toast.LENGTH_SHORT).show();
    }

    // The ledger entry and balance must be visible together even if a game is saved twice.
    private boolean grantOnce(String item, int amount) {
        int balance = localUser.money;
        String tag = localUser.syncTag;
        ActiveAndroid.beginTransaction();
        try {
            if (new Select().from(LocalCoinsTransaction.class).where("item = ?", item).exists()) return false;
            addCoinsTransaction(item, amount);
            ActiveAndroid.setTransactionSuccessful();
            return true;
        } catch (RuntimeException e) {
            localUser.money = balance;
            localUser.syncTag = tag;
            throw e;
        } finally {
            ActiveAndroid.endTransaction();
        }
    }

    private boolean ownsGame(GameInfo game) {
        return !game.hasLock() || localUser.vip || localUser.gamesUnlocked
                || localUser.parseUnlockedContent().contains("game" + (Integer.parseInt(game.getId()) + 1));
    }

    public boolean canPlaySprint(GameInfo game) {
        return ownsGame(game) || game.equals(getDailyFreeGame());
    }

    public synchronized GameInfo getDailyFreeGame() {
        if (localUser.vip || localUser.gamesUnlocked) return null;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(MemoryApplicationModel.getInstance());
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String selected = prefs.getString(PREF_TRIAL_GAME, null);
        if (!today.equals(prefs.getString(PREF_TRIAL_DAY, null))) {
            List<String> locked = new ArrayList<>();
            for (GameInfo game : Games.get().getSprintGames()) {
                if (game.getStarsToUnlock() > 0 && !ownsGame(game)) locked.add(game.getId());
            }
            selected = CoinRules.nextTrial(locked, selected);
            prefs.edit().putString(PREF_TRIAL_DAY, today).putString(PREF_TRIAL_GAME, selected).apply();
        }
        GameInfo trial = Games.get().getGameBiId(selected);
        return trial != null && !ownsGame(trial) ? trial : null;
    }

    public void setDisplayName(String displayName) {
        this.localUser.displayName = displayName;
        this.localUser.updatedAt = new Date();
        this.localUser.save();
    }

    public void chargeForOnline() {
        chargeForOnline(ONLINE_ENTRY_FEE);
    }

    public void chargeForOnline(int entryFee) {
        if (!getLocalUser().unlimitedOnline && entryFee > 0) {
            addCoinsTransaction(TYPE_START_ONLINE, -entryFee);
        }
    }

    public void refundForOnline() {
        refundForOnline(ONLINE_ENTRY_FEE);
    }

    public void refundForOnline(int entryFee) {
        if (!getLocalUser().unlimitedOnline && entryFee > 0) {
            addCoinsTransaction(TYPE_START_ONLINE, entryFee);
        }
    }

    private final Gson workoutJson = new Gson();

    private List<DbLevelInfo> workoutLevels(LocalWorkoutGame day) {
        List<DbLevelInfo> levels = workoutJson.fromJson(day.games, new TypeToken<List<DbLevelInfo>>() {}.getType());
        return levels == null ? Collections.emptyList() : levels;
    }

    private LocalWorkoutGame todayWorkout() {
        String today = getCurrentDate();
        LocalWorkoutGame day = new Select().from(LocalWorkoutGame.class).where("date = ?", today).executeSingle();
        if (day != null) return day;

        WorkoutHistory history = getWorkoutHistory();
        for (LocalGameStats stats : getLocalGameStats().values()) {
            history.setSprintStats(stats.game, stats.avgLevel, stats.maxLevel);
        }
        day = new LocalWorkoutGame();
        day.date = today;
        day.games = workoutJson.toJson(history.plan(new Random()));
        day.save();
        return day;
    }

    public synchronized void addWorkoutResult(String finishedGameId, int levelNumber) {
        LocalWorkoutGame day = todayWorkout();
        List<DbLevelInfo> levels = workoutLevels(day);
        for (DbLevelInfo level : levels) {
            if (!finishedGameId.equals(level.getGameId()) || levelNumber <= level.getLevel()) continue;
            level.setLevel(levelNumber);
            day.games = workoutJson.toJson(levels);
            day.save();
            if (isComplete(levels)) rewardCompletedWorkout(day.date);
            return;
        }
    }

    private boolean isComplete(List<DbLevelInfo> levels) {
        if (levels.size() != 4) return false;
        for (DbLevelInfo level : levels) {
            if (!level.isFinished()) return false;
        }
        return true;
    }

    public synchronized List<LevelInfo> getWorkoutGames() {
        LocalWorkoutGame day = todayWorkout();
        List<DbLevelInfo> levels = workoutLevels(day);
        List<LevelInfo> result = new ArrayList<>();
        for (DbLevelInfo level : levels) {
            GameInfo game = Games.get().getGameBiId(level.getGameId());
            if (game != null) result.add(new LevelInfo(game, level.getLevel()));
        }
        // Retry a missed award after interruption between saving the day and granting the coins.
        if (isComplete(levels)) rewardCompletedWorkout(day.date);
        return result;
    }

    public List<DayInfo> getCurrentWeekGames() {
        GregorianCalendar calendar = new GregorianCalendar();
        while (calendar.get(GregorianCalendar.DAY_OF_WEEK) != GregorianCalendar.MONDAY) {
            calendar.add(GregorianCalendar.DAY_OF_MONTH, -1);
        }
        String[] weekdays = new DateFormatSymbols().getShortWeekdays();
        List<DayInfo> result = new ArrayList<>();
        Map<String, DayInfo> days = new HashMap<>();
        for (int i = 0; i < 7; i++) {
            DayInfo day = new DayInfo();
            day.setDate(getFormattedDate(calendar.getTime()));
            day.setDayOfWeek(weekdays[calendar.get(GregorianCalendar.DAY_OF_WEEK)]);
            result.add(day);
            days.put(day.getDate(), day);
            calendar.add(GregorianCalendar.DAY_OF_MONTH, 1);
        }
        List<LocalWorkoutGame> rows = new Select().from(LocalWorkoutGame.class)
                .where("date BETWEEN ? AND ?", result.get(0).getDate(), result.get(6).getDate()).execute();
        for (LocalWorkoutGame row : rows) {
            DayInfo day = days.get(row.date);
            if (day != null) day.setDayGames(workoutLevels(row));
        }
        return result;
    }

    public WorkoutHistory getWorkoutHistory() {
        WorkoutHistory history = new WorkoutHistory(new GregorianCalendar());
        Games games = Games.get();
        for (GameInfo game : games.getSprintGames()) {
            List<Integer> trophies = games.getTrophyLevels(game);
            int category = Integer.parseInt(games.getCategoryInfo(game).getId());
            history.register(game.getId(), category, trophies.get(trophies.size() - 1));
        }
        List<LocalWorkoutGame> rows = new Select().from(LocalWorkoutGame.class).orderBy("date").execute();
        for (LocalWorkoutGame row : rows) {
            history.addDay(row.date, workoutLevels(row));
        }
        return history;
    }

    public float getWorkoutRating() {
        return getWorkoutHistory().rating();
    }

    public float getAverageWorkoutLevel(String gameId) {
        return getWorkoutHistory().averageLevel(gameId);
    }

    public List<ChallengeJsonGame> getChallengeGames(Context context) {
        updateInformation(context);
        return this.challengeJsonGames;
    }

    private void updateInformation(Context context) {
        if (this.challengeJsonGames == null || this.totalChallengeScore == null || this.totalChallengeStars == null || this.totalChallengeRating == null) {
            try {
                InputStream is = context.getAssets().open("challenge.json");
                byte[] buffer = new byte[is.available()];
                is.read(buffer);
                is.close();
                String jsonGames = new String(buffer, "UTF-8");
                is = context.getAssets().open("challenge_levels.json");
                buffer = new byte[is.available()];
                is.read(buffer);
                is.close();
                String jsonLevels = new String(buffer, "UTF-8");
                List<ChallengeJsonGame> challengeJsonGames = (List<ChallengeJsonGame>) new Gson().fromJson(jsonGames, new TypeToken<List<ChallengeJsonGame>>(){}.getType());
                List<ChallengeJsonLevel> challengeJsonLevels = (List<ChallengeJsonLevel>) new Gson().fromJson(jsonLevels, new TypeToken<List<ChallengeJsonLevel>>(){}.getType());
                List<ChallengeDbGame> savedGames = new Select().from(ChallengeDbGame.class).execute();
                Map<Integer, ChallengeDbGame> map = new HashMap<Integer, ChallengeDbGame>();
                for (ChallengeDbGame dbGame : savedGames) {
                    map.put(Integer.valueOf(dbGame.levelNumber), dbGame);
                }
                int totalScore = 0;
                int totalStars = 0;
                double totalRating = 0.0d;
                for (int i = 0; i < challengeJsonGames.size(); i++) {
                    ChallengeJsonGame challengeJsonGame = (ChallengeJsonGame) challengeJsonGames.get(i);
                    challengeJsonGame.setLevelNumber(i + 1);
                    ChallengeDbGame dbGame = (ChallengeDbGame) map.get(Integer.valueOf(challengeJsonGame.getLevelNumber()));
                    if (dbGame != null) {
                        int stars = new ChallengeScore(dbGame.goal).stars(dbGame.score);
                        challengeJsonGame.setStars(stars);
                        double rating = 1.0d + (((double) i) * 0.3d);
                        if (stars == 3) {
                            totalRating += rating;
                        } else if (stars == 2) {
                            totalRating += 0.9d * rating;
                        } else if (stars == 1) {
                            totalRating += 0.8d * rating;
                        }
                        totalStars += stars;
                        totalScore += dbGame.score;
                    }
                }
                int levelNumber = getChallengeLevelNumber(context);
                int startGame = 0;
                for (int i = 0; i < levelNumber; i++) {
                    startGame += ((ChallengeJsonLevel) challengeJsonLevels.get(i)).getGames();
                }
                this.challengeJsonGames = challengeJsonGames.subList(startGame, startGame + ((ChallengeJsonLevel) challengeJsonLevels.get(levelNumber)).getGames());
                this.totalChallengeRating = Double.valueOf(totalRating);
                this.totalChallengeStars = Integer.valueOf(totalStars);
                this.totalChallengeScore = Integer.valueOf(totalScore);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public int getChallengeLevelNumber(Context context) {
        if (this.currentLevelNumber == null) {
            this.currentLevelNumber = Integer.valueOf(PreferenceManager.getDefaultSharedPreferences(context).getInt(PREF_LEVEL_NUMBER, 0));
        }
        if (this.currentLevelNumber.intValue() > 10) {
            this.currentLevelNumber = Integer.valueOf(10);
            PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(PREF_LEVEL_NUMBER, this.currentLevelNumber.intValue()).apply();
        }
        return this.currentLevelNumber.intValue();
    }

    public String getCurrentChallengeLevelName(Context context) {
        int levelNumber = getChallengeLevelNumber(context);
        if (levelNumber > 10) {
            return null;
        }
        return context.getString(R.string.level_number_format, levelNumber + 1);
    }

    public String getNextChallengeLevelName(Context context) {
        int levelNumber = getChallengeLevelNumber(context);
        if (levelNumber >= 10) {
            return null;
        }
        return context.getString(R.string.level_number_format, levelNumber + 2);
    }

    public void prevChallengeLevelNumber(Context context) {
        int levelNumber = getChallengeLevelNumber(context);
        if (levelNumber > 0) {
            this.currentLevelNumber = Integer.valueOf(levelNumber - 1);
            PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(PREF_LEVEL_NUMBER, this.currentLevelNumber.intValue()).apply();
        }
        resetInformation();
    }

    public void nextChallengeLevelNumber(Context context) {
        int levelNumber = getChallengeLevelNumber(context);
        if (levelNumber < 10) {
            this.currentLevelNumber = Integer.valueOf(levelNumber + 1);
            PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(PREF_LEVEL_NUMBER, this.currentLevelNumber.intValue()).apply();
        }
        resetInformation();
    }

    public int addGameAndGetStars(Context context, int levelNumber, String gameId, int score, int goal, int level) {
        ChallengeDbGame challengeDbGame = (ChallengeDbGame) new Select().from(ChallengeDbGame.class).where("levelNumber = ?", Integer.valueOf(levelNumber)).executeSingle();
        if (challengeDbGame == null) {
            challengeDbGame = new ChallengeDbGame();
            challengeDbGame.createdAt = new Date();
            challengeDbGame.levelNumber = levelNumber;
        } else if (challengeDbGame.goal == goal && challengeDbGame.score >= score) {
            return new ChallengeScore(goal).stars(score);
        }
        challengeDbGame.gameId = gameId;
        challengeDbGame.updatedAt = new Date();
        challengeDbGame.score = score;
        challengeDbGame.goal = goal;
        challengeDbGame.save();
        resetInformation();
        setNeedChallengeSynchronization(true);
        if (this.localUser.challengeRating < ((float) getTotalChallengeRating(context))) {
            float sprintRating = this.localUser.rating - this.localUser.challengeRating;
            this.localUser.challengeRating = (float) getTotalChallengeRating(context);
            this.localUser.rating = this.localUser.challengeRating + sprintRating;
        }
        this.localUser.save();
        return new ChallengeScore(goal).stars(score);
    }

    public ChallengeJsonGame getGame(Context context, int levelNumber) {
        updateInformation(context);
        for (ChallengeJsonGame challengeJsonGame : this.challengeJsonGames) {
            if (challengeJsonGame.getLevelNumber() == levelNumber) {
                return challengeJsonGame;
            }
        }
        return null;
    }

    public boolean wasChallengeTutorialShowed(Context context, String analyticsName) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREFIX_IS_PLAYED + analyticsName, false);
    }

    public void setShowChallengeTutorial(Context context, String analyticsName) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(PREFIX_IS_PLAYED + analyticsName, true).apply();
    }

    private void resetInformation() {
        this.challengeJsonGames = null;
        this.totalChallengeRating = null;
        this.totalChallengeStars = null;
        this.totalChallengeScore = null;
    }

    public void setNeedChallengeSynchronization(boolean need) {
        PreferenceManager.getDefaultSharedPreferences(MemoryApplicationModel.getInstance()).edit().putBoolean(PREF_NEED_CHALLENGE_SYNCHRONIZATION, need).apply();
    }

    public double getTotalChallengeRating(Context context) {
        updateInformation(context);
        if (this.totalChallengeRating == null) {
            return 0.0d;
        }
        return this.totalChallengeRating.doubleValue();
    }

    private String getCurrentDate() {
        return getFormattedDate(new Date());
    }

    private String getFormattedDate(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date);
    }
}
