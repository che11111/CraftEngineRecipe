package dev.che1s.craftenginerecipe.api;

/** 供指令、配方文件和网页浏览器使用的 CER 物品地址。 */
public final class CerItemId {
    private static final String PREFIX = "cer-item:";

    private CerItemId() {}

    public static String format(RecipeItem item) {
        String provider = item.provider().equals("craftengine") && item.id().startsWith("minecraft:")
                ? "minecraft" : item.provider();
        return PREFIX + provider + "/" + item.id();
    }

    public static boolean isAddress(String address) {
        return address != null && address.startsWith(PREFIX);
    }

    public static RecipeItem parse(String address) {
        if (!isAddress(address)) throw new IllegalArgumentException("Expected cer-item:<provider>/<item-id>");
        int slash = address.indexOf('/', PREFIX.length());
        if (slash <= PREFIX.length() || slash == address.length() - 1) {
            throw new IllegalArgumentException("Expected cer-item:<provider>/<item-id>");
        }
        return RecipeItem.of(address.substring(PREFIX.length(), slash), address.substring(slash + 1));
    }
}
