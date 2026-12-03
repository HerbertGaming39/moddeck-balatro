package dev.moddeck.balatro;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reads a crash log and explains it.
 *
 * The point is not to repeat the stack trace: it is to say which of the handful of things
 * that actually go wrong on Android happened, in plain words, and which screen fixes it.
 * Every rule is a signature that shows up in real logs (storage grants, Lovely, Lua, RAM,
 * the network, a broken install) plus the step that resolves it.
 */
final class Crash {

    static final class Cause {
        final String title;
        final String plain;
        final String fix;
        final String action;

        Cause(String title, String plain, String fix, String action) {
            this.title = title;
            this.plain = plain;
            this.fix = fix;
            this.action = action;
        }
    }

    static final class Diagnosis {
        final String summary;
        final String exception;
        final String frame;
        final List<Cause> causes;

        Diagnosis(String summary, String exception, String frame, List<Cause> causes) {
            this.summary = summary;
            this.exception = exception;
            this.frame = frame;
            this.causes = causes;
        }

        boolean empty() {
            return causes.isEmpty();
        }
    }

    private static final Pattern EXCEPTION =
        Pattern.compile("^[A-Za-z_$][\\w.$]*(Exception|Error|Throwable)\\b.*$");

    private Crash() {
    }

    static Diagnosis analyse(String text) {
        String raw = text == null ? "" : text;
        String lower = raw.toLowerCase(Locale.US);
        String exception = firstException(raw);
        String frame = firstFrame(raw);
        List<Cause> causes = new ArrayList<Cause>();

        if (lower.contains("outofmemoryerror") || lower.contains("failed to allocate")
            || lower.contains("couldn't allocate")) {
            add(causes, "Ran out of memory",
                "Android stopped the process because it could not hand it more RAM. Long mod lists, "
                    + "large packs, several installs at once and very big texture packs are the usual reasons.",
                "Close Balatro and a few other apps, then try again. Install one mod at a time and keep "
                    + "the number of installed mods down while you test.",
                "library");
        }

        if (lower.contains("permission denied") || lower.contains("eacces")
            || lower.contains("operation not permitted")
            || (lower.contains("securityexception") && lower.contains("android/data"))) {
            add(causes, "The folder could not be written",
                "Android 11+ does not let one app write into another app's Android/data folder. Mod Deck "
                    + "installs through the folder you granted with the system picker; that grant is gone or "
                    + "the game was reinstalled and the folder changed.",
                "Open SETUP → CHOOSE FOLDER, go to Android/data/<game>/files/save and tap “Use this folder”. "
                    + "Turn on all-files access as well if the picker cannot open that far.",
                "setup");
        }

        if (lower.contains("unknownhost") || lower.contains("unable to resolve host")
            || lower.contains("sockettimeout") || lower.contains("connectexception")
            || lower.contains("network is unreachable") || lower.contains("sslhandshake")
            || lower.contains("connection reset")) {
            add(causes, "The network failed",
                "A catalogue request or a download could not reach GitHub, GameBanana or Thunderstore. "
                    + "This is a connection problem, not a broken install.",
                "Check the connection, turn off any private DNS or VPN for a moment, then retry from DOWNLOADS. "
                    + "Nothing installed so far is damaged.",
                "downloads");
        }

        if ((lower.contains("filenotfoundexception") || lower.contains("no such file"))
            && (lower.contains("mods") || lower.contains("android/data"))) {
            add(causes, "A mod folder disappeared mid-install",
                "The archive was being unpacked while the folder it was writing into was moved or deleted "
                    + "(a pack switch, a cleanup app, or the game being reinstalled).",
                "Install the mod again. If it keeps happening, switch packs only when the queue is empty.",
                "downloads");
        }

        if (lower.contains("unsatisfiedlinkerror") || lower.contains("dlopen failed")
            || lower.contains("liblovely") || lower.contains("couldn't find \"lib")
            || lower.contains("libmain.so")) {
            add(causes, "The build and the loader do not match",
                "Balatro's mod loader (Lovely) ships native libraries for specific builds. Something in the "
                    + "installed APK does not have the library the loader is looking for, or the phone's CPU "
                    + "architecture is not supported by that build.",
                "Reinstall the modded build you made with Lovely Mobile Maker, matching the game version it "
                    + "was patched for, then launch it from PLAY.",
                "play");
        }

        if (lower.contains("classnotfoundexception") || lower.contains("noclassdeffounderror")
            || lower.contains("verifyerror")) {
            add(causes, "The installed APK is incomplete",
                "The game was updated underneath a patched build, or the APK was repacked without every file. "
                    + "Classes the game expects are missing.",
                "Uninstall the modded build and install a fresh one, then install your mods again. LIBRARY → "
                    + "BACKUP keeps the mods safe while you do that.",
                "play");
        }

        if (lower.contains("stack traceback") || lower.contains("attempt to index")
            || lower.contains("attempt to call") || lower.contains("attempt to compare")
            || lower.contains("lua error") || lower.contains("smods") || lower.contains("lovely")) {
            add(causes, "A mod failed inside Balatro",
                "This is the signature of a Lua error from an installed mod: SMODS or Lovely is named in the "
                    + "trail, or the log contains a Lua traceback with the mod's own function names.",
                "Turn every mod off with LIBRARY → MODS OFF, confirm the game starts, then switch mods back on "
                    + "a few at a time. The version list lets you drop back to the build that worked.",
                "library");
        }

        if (lower.contains("database is locked") || lower.contains("sqliteexception")
            || lower.contains("sqlite")) {
            add(causes, "The save file could not be read",
                "Balatro's save data is a database. A half-written save, a sync app holding it open, or two "
                    + "copies of the game running at once can lock it.",
                "Close every Balatro window (including the vanilla build), wait a few seconds and start again. "
                    + "If it persists, copy the save folder somewhere safe before touching anything.",
                "setup");
        }

        if (lower.contains("application not responding") || lower.contains("[anr]")
            || lower.contains("input dispatching timed out") || lower.contains("anr in")) {
            add(causes, "The app stopped responding",
                "The main thread was blocked for more than five seconds. Slow storage or a very large install "
                    + "is the usual cause.",
                "Wait for the queue to finish before starting the game, and avoid installing several large mods "
                    + "at once. One install at a time in SETUP → SIMULTANEOUS INSTALLS also helps.",
                "downloads");
        }

        if (lower.contains("nullpointerexception") || lower.contains("indexoutofbounds")
            || lower.contains("illegalstateexception") || lower.contains("illegalargumentexception")
            || lower.contains("classcastexception")) {
            add(causes, "A programming error was thrown",
                "A null or out-of-range value reached code that did not expect it. In a modded Balatro this is "
                    + "usually a mod calling into a part of the game that changed between versions.",
                "Update the mod, or pin it back to the version that matched your game build with the version "
                    + "list. If the trail names dev.moddeck.balatro, send this report — that one is ours.",
                "library");
        }

        if (lower.contains("permission") && lower.contains("install")
            && lower.contains("apk")) {
            add(causes, "Android refused to install the APK",
                "The package installer needs permission for this app, or the downloaded file is incomplete.",
                "Allow “install unknown apps” for Mod Deck, then download the update again from SETUP → CHECK "
                    + "FOR UPDATES.",
                "setup");
        }

        if (causes.isEmpty()) {
            add(causes, exception.length() > 0
                    ? "Nothing matched a known pattern (" + shortName(exception) + ")"
                    : "No recognised signature in this log",
                "The log does not name one of the problems Mod Deck knows how to fix. With mods installed, the "
                    + "most likely cause is still one of them, and the fastest way to prove it is to run without mods.",
                "Tap MODS OFF below, start the game once, then switch mods back on in halves until it crashes again. "
                    + "The half that crashes holds the culprit.",
                "library");
        }

        String summary;
        if (causes.size() == 1) {
            summary = "Most likely: " + causes.get(0).title.toLowerCase(Locale.US) + ".";
        } else {
            summary = causes.size() + " possible causes, most likely: "
                + causes.get(0).title.toLowerCase(Locale.US) + ".";
        }
        return new Diagnosis(summary, exception, frame, causes);
    }

    /** The whole diagnosis as one block of text, for dialogs and reports. */
    static String format(Diagnosis diagnosis) {
        StringBuilder out = new StringBuilder();
        out.append(diagnosis.summary).append("\n");
        if (diagnosis.exception.length() > 0) out.append("\nException: ").append(diagnosis.exception).append("\n");
        if (diagnosis.frame.length() > 0) out.append("At: ").append(diagnosis.frame).append("\n");
        int index = 1;
        for (Cause cause : diagnosis.causes) {
            out.append("\n").append(index++).append(". ").append(cause.title).append("\n")
                .append(cause.plain).append("\n")
                .append("Fix: ").append(cause.fix).append("\n");
        }
        return out.toString();
    }

    private static void add(List<Cause> causes, String title, String plain, String fix, String action) {
        for (Cause cause : causes) {
            if (cause.title.equals(title)) return;
        }
        causes.add(new Cause(title, plain, fix, action));
    }

    private static String firstException(String text) {
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() == 0) continue;
            if (trimmed.startsWith("Caused by:")) {
                return trimmed.substring("Caused by:".length()).trim();
            }
            if (trimmed.startsWith("FATAL EXCEPTION")) return trimmed;
            if (EXCEPTION.matcher(trimmed).matches()) return trimmed;
        }
        return "";
    }

    private static String firstFrame(String text) {
        String[] lines = text.split("\\r?\\n");
        boolean lua = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.toLowerCase(Locale.US).startsWith("stack traceback")) {
                lua = true;
                continue;
            }
            if (lua && trimmed.length() > 0) return trimmed;
            if (!trimmed.startsWith("at ")) continue;
            String lower = trimmed.toLowerCase(Locale.US);
            if (lower.contains("balatro") || lower.contains("lovely") || lower.contains("smods")
                || lower.contains("moddeck")) {
                return trimmed;
            }
        }
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("at ")) return trimmed;
        }
        return "";
    }

    static String shortName(String exception) {
        if (exception == null || exception.length() == 0) return "";
        String value = exception;
        int colon = value.indexOf(':');
        if (colon > 0) value = value.substring(0, colon);
        int dot = value.lastIndexOf('.');
        return dot >= 0 && dot < value.length() - 1 ? value.substring(dot + 1) : value;
    }

    /** One line for a log list: the exception, or the first meaningful line. */
    static String headline(String text) {
        String exception = firstException(text == null ? "" : text);
        if (exception.length() > 0) return exception;
        String[] lines = (text == null ? "" : text).split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() > 3) return trimmed.length() > 120 ? trimmed.substring(0, 120) + "…" : trimmed;
        }
        return "empty log";
    }
}
