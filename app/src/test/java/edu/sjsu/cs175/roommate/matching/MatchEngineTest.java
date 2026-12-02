package edu.sjsu.cs175.roommate.matching;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Collections;

public class MatchEngineTest {
    private Map<String, Object> profile(Object... values) {
        Map<String, Object> profile = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) profile.put((String) values[i], values[i + 1]);
        return profile;
    }

    @Test public void comparesPreferencesAndIgnoresMissingFields() {
        MatchEngine.Result result = MatchEngine.compare("other",
                profile("budget", 1000, "sleepTime", "Early", "smoking", false, "pets", true),
                profile("budget", 1200, "sleepTime", " early ", "smoking", true));
        assertEquals(3, result.compared);
        // Budget (1200 is within 20% of 1000) and sleep time match; smoking doesn't.
        assertEquals(2, result.matched);
        assertEquals(66, result.percentage());
    }

    @Test public void budgetBoundaryAndInvalidBudget() {
        // 20% of the larger budget (100) is 20, so 80 is just inside.
        assertEquals(1, MatchEngine.compare("a", profile("budget", 100), profile("budget", 80)).matched);
        assertEquals(0, MatchEngine.compare("b", profile("budget", 100), profile("budget", 79)).matched);
        assertEquals(0, MatchEngine.compare("c", profile("budget", -1), profile("budget", 100)).compared);
    }

    @Test public void budgetMatchIsTheSameBothWays() {
        int[][] pairs = {{1000, 800}, {18000, 20000}, {18000, 10000}, {500, 2000}};
        for (int[] p : pairs) {
            assertEquals(
                    MatchEngine.compare("x", profile("budget", p[0]), profile("budget", p[1])).matched,
                    MatchEngine.compare("y", profile("budget", p[1]), profile("budget", p[0])).matched);
        }
        assertEquals(1, MatchEngine.compare("near", profile("budget", 18000), profile("budget", 20000)).matched);
        assertEquals(0, MatchEngine.compare("far", profile("budget", 18000), profile("budget", 10000)).matched);
    }

    @Test public void sortsLowerBudgetFirstWhenScoreAndCoverageTie() {
        Map<String, Object> me = profile("budget", 18000);
        MatchEngine.Result higher = MatchEngine.compare("higher", me, profile("displayName", "Higher", "budget", 17000));
        MatchEngine.Result lower = MatchEngine.compare("lower", me, profile("displayName", "Lower", "budget", 15000));
        ArrayList<MatchEngine.Result> results = new ArrayList<>(Arrays.asList(higher, lower));
        MatchEngine.sort(results);
        assertEquals("lower", results.get(0).id);
    }

    @Test public void onlyEnabledFieldsAreCompared() {
        MatchEngine.Result result = MatchEngine.compare("a",
                profile("budget", 100, "smoking", false),
                profile("budget", 100, "smoking", true),
                Collections.singleton("budget"));
        assertEquals(1, result.compared);
        assertEquals(1, result.matched);
    }

    @Test public void genderMatchesCaseInsensitively() {
        MatchEngine.Result result = MatchEngine.compare("a",
                profile("gender", "Female"), profile("gender", " female "),
                Collections.singleton("gender"));
        assertEquals(1, result.compared);
        assertEquals(1, result.matched);
        assertEquals(Collections.singletonList("gender"), result.matchedFields);
    }

    @Test public void notSharedGenderIsIgnored() {
        MatchEngine.Result result = MatchEngine.compare("a",
                profile("gender", "Not shared"), profile("gender", "Other"),
                Collections.singleton("gender"));
        assertEquals(0, result.compared);
        assertEquals(0, result.matched);
    }

    @Test public void sortsByScoreThenCoverageThenName() {
        Map<String, Object> me = profile("smoking", false, "pets", true);
        MatchEngine.Result low = MatchEngine.compare("1", me, profile("displayName", "A", "smoking", true));
        MatchEngine.Result one = MatchEngine.compare("2", me, profile("displayName", "B", "smoking", false));
        MatchEngine.Result two = MatchEngine.compare("3", me, profile("displayName", "C", "smoking", false, "pets", true));
        ArrayList<MatchEngine.Result> results = new ArrayList<>(Arrays.asList(low, one, two));
        MatchEngine.sort(results);
        assertEquals("3", results.get(0).id);
        assertEquals("2", results.get(1).id);
        assertEquals("1", results.get(2).id);
    }
}
