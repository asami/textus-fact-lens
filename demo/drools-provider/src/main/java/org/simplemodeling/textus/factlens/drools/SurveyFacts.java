package org.simplemodeling.textus.factlens.drools;

public final class SurveyFacts {
    private SurveyFacts() {}

    public sealed interface Input permits Chapter, Year {
        String id();
    }

    public record Chapter(String id, String topic) implements Input {}
    public record Year(String id, int value) implements Input {}
    public record Selection(String chapterId) {}
    public record Match(String chapterId, String yearId) {}
}
