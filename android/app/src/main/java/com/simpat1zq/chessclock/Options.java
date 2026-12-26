package com.simpat1zq.chessclock;

import android.content.SharedPreferences;

/** Everything the player can set. Saved as soon as it changes. */
final class Options {
    private final SharedPreferences prefs;
    int leftSec, rightSec, bonusSec, mode, warnSec;
    boolean split, sound, pauseWhenLifted, touch;

    Options(SharedPreferences prefs) {
        this.prefs = prefs;
        leftSec = prefs.getInt("leftSec", 300);
        rightSec = prefs.getInt("rightSec", 300);
        bonusSec = prefs.getInt("bonusSec", 3);
        mode = prefs.getInt("mode", Game.INCREMENT);
        warnSec = prefs.getInt("warnSec", 20);
        split = prefs.getBoolean("split", false);
        sound = prefs.getBoolean("sound", true);
        pauseWhenLifted = prefs.getBoolean("pauseWhenLifted", true);
        touch = prefs.getBoolean("touch", false);
    }

    void save() {
        prefs.edit().putInt("leftSec", leftSec).putInt("rightSec", rightSec).putInt("bonusSec", bonusSec)
                .putInt("mode", mode).putInt("warnSec", warnSec).putBoolean("split", split)
                .putBoolean("sound", sound).putBoolean("pauseWhenLifted", pauseWhenLifted)
                .putBoolean("touch", touch).apply();
    }

    Game newGame() {
        return new Game(leftSec * 1000L, (split ? rightSec : leftSec) * 1000L, bonusSec * 1000L, mode);
    }

    private static String minutes(int sec) {
        return sec % 60 == 0 ? String.valueOf(sec / 60) : Game.format(Math.max(sec, 20) * 1000L);
    }

    /** Such as "5 + 3" or "10 vs 5, delay 2". */
    String summary() {
        String time = split && leftSec != rightSec ? minutes(leftSec) + " vs " + minutes(rightSec) : minutes(leftSec);
        if (bonusSec == 0) return time + " min";
        return mode == Game.INCREMENT ? time + " + " + bonusSec
                : time + (mode == Game.DELAY ? ", delay " : ", Bronstein ") + bonusSec;
    }
}
