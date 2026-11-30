# Пример Java-сервиса

Пример показывает структуру небольшого сервиса, имена методов и форматирование. При работе в существующем проекте следуй его соглашениям.

```java
import java.util.Map;
import java.util.Optional;

public class FeatureToggleService {

    private final Map<String, Boolean> featureStates;

    public FeatureToggleService(Map<String, Boolean> featureStates) {
        this.featureStates = Map.copyOf(featureStates);
    }

    public boolean isFeatureEnabled(String featureName) {
        return findFeatureState(featureName)
                .orElseThrow(() -> new IllegalArgumentException("Настройка не найдена — " + featureName));
    }

    private Optional<Boolean> findFeatureState(String featureName) {
        return Optional.ofNullable(featureStates.get(featureName));
    }
}
```
