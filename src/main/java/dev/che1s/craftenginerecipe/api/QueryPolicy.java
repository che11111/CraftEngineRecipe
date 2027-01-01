package dev.che1s.craftenginerecipe.api;

/** 允许玩家点击该配方槽位时进行的查询。 */
public record QueryPolicy(boolean recipe, boolean usage) {
    public static final QueryPolicy BOTH = new QueryPolicy(true, true);
    public static final QueryPolicy NONE = new QueryPolicy(false, false);
}
