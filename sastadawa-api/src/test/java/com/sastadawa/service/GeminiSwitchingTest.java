package com.sastadawa.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The automatic model / key switching, with a fake Gemini that fails on purpose (no real calls, no quota). */
class GeminiSwitchingTest {

    static final String OK = "{\"medicines\":[{\"name\":\"Pan 40\",\"salt\":\"Pantoprazole\",\"strength\":\"40mg\"}]}";

    /** 3 keys (k1, k2, k3) and 3 models (main, lite1, lite2). */
    private GeminiService gemini() {
        return new GeminiService("k1", "k2,k3", "main", 30000, 2, "lite1,lite2", 55000);
    }

    private static RuntimeException status(int code) {
        HttpStatus s = HttpStatus.valueOf(code);
        return code >= 500 ? HttpServerErrorException.create(s, s.name(), HttpHeaders.EMPTY, new byte[0], null)
                : HttpClientErrorException.create(s, s.name(), HttpHeaders.EMPTY, new byte[0], null);
    }

    /** Fake Gemini: "key|model" -> what to do (an exception to throw, else answer OK). Records every call in order. */
    private static BiFunction<String, String, String> fake(Map<String, RuntimeException> failures, List<String> calls) {
        return (key, model) -> {
            String id = key + "|" + model;
            calls.add(id);
            RuntimeException e = failures.get(id);
            if (e == null) e = failures.get(key + "|*");
            if (e != null) throw e;
            return OK;
        };
    }

    @Test
    void quotaUsedUpMovesToTheNextModelOfTheSameKey() {
        var calls = new ArrayList<String>();
        var read = gemini().withRetries(fake(Map.of("k1|main", status(429)), calls), "read");
        assertThat(read.prescription().medicines()).hasSize(1);
        assertThat(calls).containsExactly("k1|main", "k1|lite1");
    }

    @Test
    void allModelsOfAKeyUsedUpMovesToTheNextKey() {
        var calls = new ArrayList<String>();
        gemini().withRetries(fake(Map.of("k1|main", status(429), "k1|lite1", status(429), "k1|lite2", status(429)), calls), "read");
        assertThat(calls).containsExactly("k1|main", "k1|lite1", "k1|lite2", "k2|main");
    }

    @Test
    void aRejectedKeyIsSkippedAtOnce() {
        var calls = new ArrayList<String>();
        gemini().withRetries(fake(Map.of("k1|*", status(400), "k2|*", status(403)), calls), "read");
        assertThat(calls).containsExactly("k1|main", "k2|main", "k3|main");
    }

    @Test
    void aBusyModelIsRetriedOnceThenTheNextModelIsUsed() {
        var calls = new ArrayList<String>();
        gemini().withRetries(fake(Map.of("k1|main", status(503)), calls), "read");
        assertThat(calls).containsExactly("k1|main", "k1|main", "k1|lite1");
    }

    @Test
    void aTimeoutMovesToTheNextModelWithoutWaitingAgain() {
        var calls = new ArrayList<String>();
        gemini().withRetries(fake(Map.of("k1|main", new ResourceAccessException("Read timed out")), calls), "read");
        assertThat(calls).containsExactly("k1|main", "k1|lite1");
    }

    @Test
    void aUsedUpModelIsSkippedOnTheNextScan() {
        var g = gemini();
        var failures = Map.<String, RuntimeException>of("k1|main", status(429));
        g.withRetries(fake(failures, new ArrayList<>()), "read");
        var second = new ArrayList<String>();
        g.withRetries(fake(failures, second), "read");
        assertThat(second).containsExactly("k1|lite1");   // no time wasted on the used-up model
    }

    @Test
    void everythingFailingGivesTheUserAPlainMessage() {
        var calls = new ArrayList<String>();
        var allRefused = Map.<String, RuntimeException>of("k1|*", status(400), "k2|*", status(400), "k3|*", status(403));
        assertThatThrownBy(() -> gemini().withRetries(fake(allRefused, calls), "read"))
                .hasMessage("The AI service refused the request (the API keys were not accepted). Please try again later.");
        assertThat(calls).containsExactly("k1|main", "k2|main", "k3|main");
    }

    @Test
    void whenEverythingIsCoolingDownItStillTries() {
        var g = gemini();
        var allUsedUp = new java.util.HashMap<String, RuntimeException>();
        for (String k : List.of("k1", "k2", "k3"))
            for (String m : List.of("main", "lite1", "lite2")) allUsedUp.put(k + "|" + m, status(429));
        assertThatThrownBy(() -> g.withRetries(fake(allUsedUp, new ArrayList<>()), "read"))
                .hasMessageContaining("free daily limit");
        // quotas reset: the next scan must not be blocked by the cool-down
        var calls = new ArrayList<String>();
        assertThat(g.withRetries(fake(Map.of(), calls), "read").prescription().medicines()).hasSize(1);
        assertThat(calls).containsExactly("k1|main");
    }
}
