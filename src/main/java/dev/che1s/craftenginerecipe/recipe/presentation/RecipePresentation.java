package dev.che1s.craftenginerecipe.recipe.presentation;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.gui.VanillaStationPage;

/** 与具体配方来源解耦的合成器展示规则。 */
public final class RecipePresentation {
    private static final String API_RECIPE_PREFIX = "cer_api:";
    private static final String SLIMEFUN_BACKGROUND = "cer_slimefun_gui:recipe_gui_3x3";
    private static final String SLIMEFUN_6X6_BACKGROUND = "cer_slimefun_gui:recipe_gui_6x6";

    private RecipePresentation() {
    }

    /** 游戏和网页共用。原版工作站容纳不下这份配方时，交给箱子布局。 */
    public static String nativePage(DisplayRecipe recipe) {
        String page = requestedNativePage(recipe);
        return nativePageOverflows(recipe, page) ? null : page;
    }

    public static boolean nativePageOverflows(DisplayRecipe recipe) {
        return nativePageOverflows(recipe, requestedNativePage(recipe));
    }

    private static boolean nativePageOverflows(DisplayRecipe recipe, String page) {
        VanillaStationPage station = VanillaStationPage.from(page);
        return station != null && !station.canDisplay(recipe);
    }

    /** 早期随包的原版配方由工作站 ID 决定页面。 */
    private static String requestedNativePage(DisplayRecipe recipe) {
        String explicit = recipe.layout().page();
        if (explicit != null || !recipe.id().startsWith("minecraft_data:")) return explicit;
        String station = recipe.workstation().id();
        if (MinecraftStationText.key(station) == null) return null;
        return station.equals("minecraft:campfire_cooking") ? "campfire" : station.substring("minecraft:".length());
    }

    /** 模型非空时，该提示区域会显示当前配方的说明。 */
    public static String descriptionModel(DisplayRecipe recipe, RecipeIngredient ingredient) {
        return KaleidoscopePresentation.isInformationIngredient(recipe.id(), ingredient)
                ? KaleidoscopePresentation.INFORMATION_ITEM_MODEL : null;
    }

    public static String backgroundImage(String recipeId, String workstationId) {
        return backgroundImage(recipeId, workstationId, -1);
    }

    public static String backgroundImage(String recipeId, String workstationId, int workstationSlot) {
        // API 页面按实际配方选择模板，工作站 ID 仅标识图标和分类。
        if (recipeId != null && recipeId.startsWith(API_RECIPE_PREFIX)) return null;
        if (recipeId != null && recipeId.startsWith("farmersdelightpro:")
                && "farmersdelight:skillet".equals(workstationId)) {
            return "cer_fdpro_gui:fd_pot_menu";
        }
        if (workstationId != null && workstationId.startsWith("slimefun:")
                && workstationSlot == 7) {
            return SLIMEFUN_6X6_BACKGROUND;
        }
        return backgroundImage(workstationId);
    }

    public static String backgroundImage(String workstationId) {
        if (workstationId == null) return null;
        if (workstationId.startsWith("customcrops:pot/")) {
            return "cer_ccrops_gui:customcrops_gui";
        }
        if (workstationId.startsWith("slimefun:")) {
            if (workstationId.equals("slimefun:infinityexpansion/infinity_forge")) {
                return SLIMEFUN_6X6_BACKGROUND;
            }
            return SLIMEFUN_BACKGROUND;
        }
        return switch (workstationId) {
            case "kc:chopping_board" -> "cer_kc_gui:chopping_board_gui";
            case "kc:millstone" -> "cer_kc_gui:millstone_gui";
            case "kc:pot" -> "cer_kc_gui:pot_gui";
            case "kc:shawarma" -> "cer_kc_gui:shawarma_spit_gui";
            case "kc:stockpot" -> "cer_kc_gui:stockpot_gui";
            case "kc:steamer" -> "cer_kc_gui:steamer_full_lid";
            case "kc:teapot" -> "cer_kc_gui:teapot_gui";
            case "farmersdelight:skillet" -> "cer_fd_gui:fd_pot_menu";
            case "minecraft:tree_growth" -> "cer_vanilla_gui:recipe_tree";
            case "minecraft:cultivation" -> "cer_vanilla_gui:recipe_cultivation";
            default -> null;
        };
    }

    public static boolean shouldApplyGuiBackground(String workstationId, String rawTitle) {
        return backgroundImage(workstationId) != null
                && (rawTitle == null || !rawTitle.contains("<image:"));
    }

    public static boolean shouldApplyGuiBackground(String recipeId, String workstationId, String rawTitle) {
        return shouldApplyGuiBackground(recipeId, workstationId, -1, rawTitle);
    }

    public static boolean shouldApplyGuiBackground(String recipeId, String workstationId,
                                                   int workstationSlot, String rawTitle) {
        return backgroundImage(recipeId, workstationId, workstationSlot) != null
                && (rawTitle == null || !rawTitle.contains("<image:"));
    }

    public static String emphasizedFarmerTitle(String workstationId, String title) {
        String fixedTitle = farmerFixedTitle(workstationId);
        if (fixedTitle == null || title == null || title.startsWith(RecipeLayout.JSON_TITLE_PREFIX)
                || title.contains("<bold>" + fixedTitle + "</bold>")) return title;
        return title.replace(fixedTitle, "<bold>" + fixedTitle + "</bold>");
    }

    public static String farmerFixedTitle(String workstationId) {
        if (workstationId == null) return null;
        if (workstationId.equals("farmersdelight:cooking_pot")
                || workstationId.startsWith("farmersdelight:cooking_pot/")) return "农夫乐事·烹饪锅";
        if (workstationId.equals("farmersdelight:cutting_board")) return "农夫乐事·砧板";
        if (workstationId.equals("farmersdelight:special")) return "农夫乐事·特殊配方";
        return null;
    }

    public static boolean usesSourceLoreOnly(String recipeId) {
        return recipeId != null && (recipeId.startsWith("kc:")
                || recipeId.startsWith("farmersdelight:")
                || recipeId.startsWith("farmersdelightpro:"));
    }

    public static String title(String background, String label) {
        boolean farmersDelight = background.startsWith("cer_fd_gui:")
                || background.startsWith("cer_fdpro_gui:");
        int offset = farmersDelight ? -2 : -8;
        int shift = farmersDelight ? -163 : -168;
        return "<#FFFFFF><shift:" + offset + "><image:" + background
                + "><shift:" + shift + "><#000000><bold>" + label + "</bold></#000000>";
    }

    public static String title(String background, String label, String namePrefix) {
        boolean farmersDelight = background.startsWith("cer_fd_gui:")
                || background.startsWith("cer_fdpro_gui:");
        int offset = farmersDelight ? -2 : -8;
        int shift = farmersDelight ? -163 : -168;
        return "<#FFFFFF><shift:" + offset + "><image:" + background
                + "><shift:" + shift + ">" + namePrefix + label;
    }
}
