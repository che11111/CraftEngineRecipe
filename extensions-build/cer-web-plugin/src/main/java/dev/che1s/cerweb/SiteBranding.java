package dev.che1s.cerweb;

import org.bukkit.configuration.ConfigurationSection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

record SiteBranding(String serverName, String logo, String favicon, String footerCopyright) {
    private static final String DEFAULT_IMAGE = "assets/CraftEngineRecipe.png";
    private static final Set<String> IMAGE_TYPES = Set.of("png", "jpg", "jpeg", "webp");

    static SiteBranding read(ConfigurationSection config) {
        return new SiteBranding(config.getString("website.server-name", "").strip(),
                config.getString("website.logo", "").strip(), config.getString("website.favicon", "").strip(),
                config.getString("website.footer-copyright", "").strip());
    }

    void installImages(Path base, Path site) throws IOException {
        if (logo.isEmpty() && favicon.isEmpty()) return;
        Path index = site.resolve("index.html");
        String html = Files.readString(index);
        String logoPath = copyImage(base, site, logo, "logo");
        String iconPath = copyImage(base, site, favicon, "favicon");
        html = html.replace("src=\"" + DEFAULT_IMAGE + "\"", "src=\"" + logoPath + "\"")
                .replace("href=\"" + DEFAULT_IMAGE + "\"", "href=\"" + iconPath + "\"");
        Files.writeString(index, html);
    }

    private static String copyImage(Path base, Path site, String configured, String role) throws IOException {
        if (configured.isEmpty()) return DEFAULT_IMAGE;
        Path source = WebDataDirectory.resolveAsset(base, configured);
        String name = source.getFileName().toString();
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!IMAGE_TYPES.contains(extension) && !(role.equals("favicon") && extension.equals("ico")))
            throw new IOException("Unsupported website." + role + " image format: " + configured);
        if (!Files.isRegularFile(source)) throw new IOException("Missing website." + role + " image: " + source);
        String asset = "assets/" + role + "." + extension;
        Files.copy(source, site.resolve(asset));
        return asset;
    }
}
