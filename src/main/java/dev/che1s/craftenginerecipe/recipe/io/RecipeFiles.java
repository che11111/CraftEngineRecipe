package dev.che1s.craftenginerecipe.recipe.io;

import java.nio.file.Path;
import java.util.Locale;

/** 加载、轮询和已完成导出检测共用的文件筛选规则。 */
public final class RecipeFiles {
    private RecipeFiles() { }

    public static boolean isRecipe(Path relative) {
        String name = relative.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".yml") && !name.endsWith(".yaml")) return false;
        for (Path part : relative) {
            String segment = part.toString().toLowerCase(Locale.ROOT);
            if (segment.startsWith(".") || segment.equals("example") || segment.equals("examples")
                    || segment.startsWith("example.") || segment.startsWith("example-")
                    || segment.endsWith("-example.yml") || segment.endsWith("-example.yaml")) return false;
        }
        return true;
    }
}
