package com.yomii_app.backend.ai;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

// Bộ nhớ đệm nhỏ cho kết quả AI (bỏ bớt mục cũ nhất khi đầy)
public class AiCache<T> {
    private final Map<String, T> map;

    public AiCache(int size) {
        map = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, T> eldest) {
                return size() > size;
            }
        });
    }

    public T get(String key, Supplier<T> compute) {
        T value = map.get(key);
        if (value == null) {
            value = compute.get();
            map.put(key, value);
        }
        return value;
    }

    public void clear() {
        map.clear();
    }
}
