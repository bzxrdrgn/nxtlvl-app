package com.lmscrm.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits text written by teachers (instructions, readings, announcements) into plain-text parts and YouTube videos,
 * so a YouTube link pasted on its own shows as an embedded player. Text is always shown escaped.
 */
public final class RichText {

    /** One piece of the text: either text or a YouTube video id. */
    public record Part(String text, String youtubeId) {
        public boolean isVideo() { return youtubeId != null; }
    }

    private static final Pattern YOUTUBE_URL = Pattern.compile(
            "https?://(?:www\\.|m\\.|music\\.)?(?:youtu\\.be/|youtube(?:-nocookie)?\\.com/(?:watch\\?(?:[^\\s#]*?&)?v=|embed/|shorts/|live/|v/))"
                    + "([A-Za-z0-9_-]{11})[^\\s]*");

    private RichText() {}

    public static List<Part> parts(String text) {
        List<Part> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        Matcher m = YOUTUBE_URL.matcher(text);
        int at = 0;
        while (m.find()) {
            addText(out, text.substring(at, m.start()));
            out.add(new Part(null, m.group(1)));
            at = m.end();
        }
        addText(out, text.substring(at));
        return out;
    }

    private static void addText(List<Part> out, String s) {
        String t = s.strip();
        if (!t.isEmpty()) out.add(new Part(t, null));
    }

    /** True when the text holds at least one YouTube link. */
    public static boolean hasVideo(String text) { return text != null && YOUTUBE_URL.matcher(text).find(); }
}
