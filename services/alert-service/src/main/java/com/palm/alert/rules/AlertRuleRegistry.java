package com.palm.alert.rules;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Selects the strategies for an event type. All {@link AlertRule} beans register themselves. */
@Component
public class AlertRuleRegistry {

    private final Map<String, List<AlertRule>> byType;

    public AlertRuleRegistry(List<AlertRule> rules) {
        this.byType = rules.stream().collect(Collectors.groupingBy(AlertRule::eventType));
    }

    public List<AlertRule> rulesFor(String eventType) {
        return byType.getOrDefault(eventType, List.of());
    }

    public Map<String, List<String>> describe() {
        return byType.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> e.getValue().stream().map(r -> r.getClass().getSimpleName()).sorted().toList()));
    }
}
