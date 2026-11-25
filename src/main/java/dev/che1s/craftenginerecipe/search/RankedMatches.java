package dev.che1s.craftenginerecipe.search;

import net.momirealms.craftengine.core.util.Key;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;


public final class RankedMatches {
    private final int limit;
    private final List<Set<Key>> ranks = new ArrayList<>(7);
    private final Map<Key, Integer> bestRanks = new HashMap<>();

    public RankedMatches(int limit) {
        this.limit = Math.max(0, limit);
        for (int i = 0; i < 7; i++) this.ranks.add(new LinkedHashSet<>());
    }

    public void add(int rank, Key id) {
        Integer previous = this.bestRanks.get(id);
        if (previous != null && previous <= rank) return;
        Set<Key> bucket = this.ranks.get(rank);
        if (bucket.size() >= this.limit) return;
        if (previous != null) this.ranks.get(previous).remove(id);
        bucket.add(id);
        this.bestRanks.put(id, rank);
    }

    public List<Key> result() {
        List<Key> result = new ArrayList<>();
        for (Set<Key> bucket : this.ranks) {
            for (Key id : bucket) {
                if (result.size() == this.limit) return List.copyOf(result);
                result.add(id);
            }
        }
        return List.copyOf(result);
    }
}
