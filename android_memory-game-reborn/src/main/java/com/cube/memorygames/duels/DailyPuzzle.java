package com.cube.memorygames.duels;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The MG1 code identifies this exact question sequence, independent of other game RNGs. */
final class DailyPuzzle {
    private static final Pattern CODE = Pattern.compile("MG1-([0-9]{8})-([0-9]{3})-([0-9]{2})");
    static final int MEMORY_TARGETS = 5;
    static final int COLOR_QUESTIONS = 10;
    final boolean[] targets = new boolean[16];
    final int[] numbers;
    final int[] words = new int[COLOR_QUESTIONS];
    final int[] inks = new int[COLOR_QUESTIONS];
    final int[] circles = new int[COLOR_QUESTIONS];
    final String day;

    DailyPuzzle(String day) {
        this.day = day;
        Random random = new Random(Long.parseLong(day.replace("-", "")));
        int[] memory = shuffledBoard(random);
        for (int i = 0; i < MEMORY_TARGETS; i++) targets[memory[i] - 1] = true;
        numbers = shuffledBoard(random);
        for (int i = 0; i < COLOR_QUESTIONS; i++) {
            words[i] = random.nextInt(6);
            inks[i] = (words[i] + 1 + random.nextInt(5)) % 6;
            circles[i] = random.nextBoolean() ? words[i] : inks[i];
        }
    }

    private static int[] shuffledBoard(Random random) {
        int[] cells = new int[16];
        for (int i = 0; i < cells.length; i++) {
            int position = random.nextInt(i + 1);
            cells[i] = cells[position];
            cells[position] = i + 1;
        }
        return cells;
    }

    static int schultePoints(int solved, long remainingMillis) {
        int bonus = solved == 16 ? (int) Math.min(20, Math.max(0, remainingMillis / 1000)) : 0;
        return solved * 5 + bonus;
    }

    private static SimpleDateFormat calendar() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("GMT+08:00"));
        format.setLenient(false);
        return format;
    }

    static String dayAt(long millis) {
        return calendar().format(new Date(millis));
    }

    static String code(String day, int total) {
        String digits = day.replace("-", "");
        long check = (Long.parseLong(digits) * 1000 + total) % 97;
        return String.format(Locale.US, "MG1-%s-%03d-%02d", digits, total, check);
    }

    static final class Invite {
        final String day;
        final int score;

        Invite(String day, int score) {
            this.day = day;
            this.score = score;
        }
    }

    static Invite parse(String text, String today) {
        String normalized = text.trim().toUpperCase(Locale.US);
        Matcher match = CODE.matcher(normalized);
        if (!match.matches()) return null;
        String digits = match.group(1);
        String day = digits.substring(0, 4) + "-" + digits.substring(4, 6) + "-" + digits.substring(6);
        int score = Integer.parseInt(match.group(2));
        if (score > 300 || day.compareTo(today) > 0 || !code(day, score).equals(normalized)) return null;
        try {
            calendar().parse(day);
            return new Invite(day, score);
        } catch (ParseException invalidDate) {
            return null;
        }
    }
}
