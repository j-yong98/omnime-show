package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

public final class TurnTaint {
    private static final Pattern SPACES = Pattern.compile("Whitespace pattern");

    private final AtomicBoolean marked = new AtomicBoolean();

    private final AtomicBoolean guessed = new AtomicBoolean();

    public static boolean newTo(String said, Collection<String> others) {
        String mine = plain(said);
        return others.stream()
                .filter(text -> text != null && !plain(text).isEmpty())
                .anyMatch(text -> !mine.contains(plain(text)));
    }

    private static String plain(String text) {
        return text == null ? "" : SPACES.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    }

    public void mark() {
        marked.set(true);
    }

    public boolean marked() {
        return marked.get();
    }

    public void markGuessed() {
        guessed.set(true);
    }

    public boolean guessed() {
        return guessed.get();
    }
}
