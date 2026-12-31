package com.jobmatch.llm;

import com.jobmatch.llm.MatchResult.CvSuggestion;
import com.jobmatch.llm.MatchResult.Importance;
import com.jobmatch.llm.MatchResult.Requirement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the model's JSON text into a {@link MatchResult} and refuses anything that does not fit.
 * Structured output already constrains the shape; this class still checks it, because the
 * model can return an empty list, a score of 140, or blank names that the schema allows.
 */
public final class MatchResultParser {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    static final int MAX_ITEMS = 60;

    private MatchResultParser() {}

    public static MatchResult parse(String text) {
        if (text == null || text.isBlank()) throw new LlmException("LLM returned an empty answer");
        JsonNode root;
        try {
            root = JSON.readTree(stripFences(text));
        } catch (JacksonException e) {
            throw new LlmException("LLM answer is not valid JSON", e);
        }
        if (root == null || !root.isObject()) throw new LlmException("LLM answer is not a JSON object");

        List<Requirement> requirements = new ArrayList<>();
        Map<String, Requirement> seen = new LinkedHashMap<>();
        for (JsonNode n : array(root, "requirements")) {
            String name = requiredText(n, "name", "requirements[].name");
            Importance importance = importance(n.path("importance").asString(""));
            if (!n.path("matched").isBoolean()) throw new LlmException("requirements[].matched must be true or false");
            Requirement r = new Requirement(name, importance, n.path("matched").asBoolean(), text(n, "evidence"));
            seen.putIfAbsent(name.toLowerCase(Locale.ROOT), r);   // drop duplicate names, keep the first
        }
        requirements.addAll(seen.values());
        if (requirements.isEmpty()) throw new LlmException("LLM found no requirements in the job posting");

        JsonNode score = root.path("score");
        if (!score.isIntegralNumber()) throw new LlmException("score must be an integer");
        int llmScore = score.asInt();
        if (llmScore < 0 || llmScore > 100) throw new LlmException("score must be between 0 and 100, got " + llmScore);

        // Missing skills: what the model listed, plus every MUST requirement it marked as not matched.
        List<String> missing = new ArrayList<>();
        for (JsonNode n : array(root, "missingSkills")) addSkill(missing, n.asString(""));
        for (Requirement r : requirements) {
            if (!r.matched() && r.importance() == Importance.MUST) addSkill(missing, r.name());
        }

        List<CvSuggestion> suggestions = new ArrayList<>();
        for (JsonNode n : array(root, "suggestions")) {
            String s = text(n, "suggestion");
            if (!s.isEmpty()) suggestions.add(new CvSuggestion(blankTo(text(n, "section"), "General"), s));
        }

        return new MatchResult(
                text(root, "jobTitle"),
                text(root, "company"),
                List.copyOf(requirements),
                llmScore,
                List.copyOf(missing),
                List.copyOf(suggestions),
                text(root, "summary"));
    }

    private static final Set<String> FILLER = Set.of("a", "an", "the", "and", "or", "of", "in", "with", "for", "to",
            "not", "no", "explicitly", "clearly", "shown", "mentioned", "listed", "evident", "experience",
            "knowledge", "skill", "skills", "workflow", "workflows", "using", "use", "basic", "strong", "proficiency");

    /**
     * Adds a skill unless it is a near-duplicate of one already listed: the same words once case,
     * punctuation, plurals and filler such as "(not explicitly shown)" are ignored, or one word set
     * contained in the other ("Git and pull requests" vs "Git pull request workflow").
     */
    static void addSkill(List<String> skills, String raw) {
        String skill = raw == null ? "" : raw.strip();
        Set<String> words = keyWords(skill);
        if (words.isEmpty()) return;
        for (String existing : skills) {
            Set<String> other = keyWords(existing);
            if (other.containsAll(words) || words.containsAll(other)) return;
        }
        skills.add(skill);
    }

    private static Set<String> keyWords(String s) {
        Set<String> words = new HashSet<>();
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#.]+")) {
            w = w.replaceAll("^\\.+|\\.+$", "");
            if (w.isEmpty() || FILLER.contains(w)) continue;
            if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) w = w.substring(0, w.length() - 1);
            words.add(w);
        }
        return words;
    }

    /** Models sometimes wrap JSON in ```json fences even when told not to. */
    static String stripFences(String text) {
        String t = text.strip();
        if (t.startsWith("```")) {
            int firstNewline = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) t = t.substring(firstNewline + 1, lastFence).strip();
        }
        return t;
    }

    private static List<JsonNode> array(JsonNode root, String field) {
        JsonNode n = root.path(field);
        if (!n.isArray()) throw new LlmException(field + " must be an array");
        if (n.size() > MAX_ITEMS) throw new LlmException(field + " has too many items (" + n.size() + ")");
        List<JsonNode> out = new ArrayList<>();
        n.forEach(out::add);
        return out;
    }

    private static Importance importance(String raw) {
        try {
            return Importance.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new LlmException("requirements[].importance must be MUST or NICE, got '" + raw + "'");
        }
    }

    private static String requiredText(JsonNode n, String field, String label) {
        String s = text(n, field);
        if (s.isEmpty()) throw new LlmException(label + " must not be blank");
        return s;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isString() ? v.asString().strip() : "";
    }

    private static String blankTo(String s, String fallback) {
        return s.isEmpty() ? fallback : s;
    }
}
