package edu.sjsu.cs175.roommate.matching;

import java.util.Comparator;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compares fields available on both profiles. */
public final class MatchEngine {
    private MatchEngine() { }
    public static final double BUDGET_TOLERANCE = 0.2;
    public static final List<String> MATCHING_FIELDS = Arrays.asList(
            "budget", "sleepTime", "cleanliness", "smoking", "pets", "gender");

    public static final class Result {
        /** {@code name} is empty when the user hasn't set one; the screen shows a fallback. */
        public final String id, name;
        public final int matched, compared;
        public final Double budget;
        public final List<String> matchedFields;
        Result(String id, String name, int matched, int compared, Double budget,
               List<String> matchedFields) {
            this.id = id; this.name = name; this.matched = matched; this.compared = compared;
            this.budget = budget;
            this.matchedFields = Collections.unmodifiableList(new ArrayList<>(matchedFields));
        }
        public int percentage() { return compared == 0 ? 0 : matched * 100 / compared; }
    }
    public static Result compare(String id, Map<String, Object> me, Map<String, Object> other) {
        return compare(id, me, other, new LinkedHashSet<>(MATCHING_FIELDS));
    }

    public static Result compare(String id, Map<String, Object> me, Map<String, Object> other,
                                 Set<String> enabledFields) {
        int matched = 0, compared = 0;
        Double candidateBudget = null;
        List<String> matchedFields = new ArrayList<>();
        if (enabledFields.contains("budget")) {
            Object a = me.get("budget"), b = other.get("budget");
            if (a instanceof Number && b instanceof Number) {
                double x = ((Number) a).doubleValue(), y = ((Number) b).doubleValue();
                if (x >= 0 && y >= 0) {
                    candidateBudget = y;
                    compared++;
                    // Two-way: budgets match when they differ by at most 20% of the larger one,
                    // so both people see the same result for each other.
                    if (Math.abs(x - y) <= Math.max(x, y) * BUDGET_TOLERANCE) {
                        matched++;
                        matchedFields.add("budget");
                    }
                }
            }
        }
        for (String field : MATCHING_FIELDS.subList(1, MATCHING_FIELDS.size())) {
            if (!enabledFields.contains(field)) continue;
            Object a = me.get(field), b = other.get(field);
            if (a == null || b == null || a.toString().trim().isEmpty() || b.toString().trim().isEmpty()) continue;
            if (field.equals("gender")
                    && (a.toString().trim().equalsIgnoreCase("Not shared")
                    || b.toString().trim().equalsIgnoreCase("Not shared"))) continue;
            compared++;
            if (a.toString().trim().equalsIgnoreCase(b.toString().trim())) {
                matched++;
                matchedFields.add(field);
            }
        }
        Object name = other.get("displayName");
        return new Result(id, name instanceof String && !((String) name).trim().isEmpty() ? ((String) name).trim() : "", matched, compared, candidateBudget, matchedFields);
    }
    public static void sort(List<Result> results) {
        results.sort(Comparator.comparingInt(Result::percentage).reversed()
                .thenComparing(Comparator.comparingInt((Result r) -> r.compared).reversed())
                .thenComparingDouble(r -> r.budget == null ? Double.POSITIVE_INFINITY : r.budget)
                .thenComparing(r -> r.name, String.CASE_INSENSITIVE_ORDER).thenComparing(r -> r.id));
    }
}
