package dev.veryue.vuequests.models.criteria;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

public class CriteriaContext {
    public static final CriteriaContext UNCACHED = new CriteriaContext(false);

    private final boolean caching;
    private Map<Function<?, ?>, Map<Object, Object>> values;

    public CriteriaContext() {
        this(true);
    }

    CriteriaContext(boolean caching) {
        this.caching = caching;
    }

    @SuppressWarnings("unchecked")
    public <C, V> V read(C component, Function<C, V> extractor) {
        if (!caching) {
            return extractor.apply(component);
        }
        if (values == null) {
            values = new IdentityHashMap<>();
        }
        Map<Object, Object> extracted = values.computeIfAbsent(extractor, _ -> new IdentityHashMap<>());
        Object value = extracted.get(component);
        if (value == null) {
            V prepared = extractor.apply(component);
            extracted.put(component, prepared);
            return prepared;
        }
        return (V) value;
    }
}
