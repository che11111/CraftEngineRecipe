package dev.che1s.craftenginerecipe.platform;

/** 平台能力由实际 API 决定，与用于构建的版本分组无关。 */
public interface PlatformCapabilities {
    boolean isGlobalTickThread();

    boolean itemModels();

    boolean folia();
}
