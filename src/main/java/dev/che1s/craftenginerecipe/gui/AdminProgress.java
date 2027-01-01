package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** 每位管理员获得一条本地化进度条，计数取自正在运行的任务。 */
public final class AdminProgress {
    private final CraftEngineRecipePlugin plugin;
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final Map<UUID, BossBar> visible = new ConcurrentHashMap<>();
    private boolean scheduled;
    private volatile boolean stopped;

    public AdminProgress(CraftEngineRecipePlugin plugin) { this.plugin = plugin; }

    /** 在全局线程调用。新任务只替换同一类型的旧任务。 */
    public Job begin(String kind, String phase) {
        var job = new Job(kind, phase);
        if (this.stopped) return job;
        this.jobs.remove(kind);
        this.jobs.put(kind, job);
        if (!this.scheduled) {
            this.scheduled = true;
            this.plugin.tasks().globalLater(this::refresh, 1);
        }
        return job;
    }

    private void refresh() {
        if (this.stopped) return;
        long now = System.nanoTime();
        Frame current = null;
        for (var iter = this.jobs.values().iterator(); iter.hasNext();) {
            Job job = iter.next();
            Frame frame = job.frame;
            int bucket = frame.percent() / 25;
            if (!frame.phase.equals(job.loggedPhase) || bucket != job.loggedBucket) {
                job.loggedPhase = frame.phase;
                job.loggedBucket = bucket;
                this.plugin.getLogger().info(this.plugin.lang().text("progress." + frame.kind) + " · "
                        + this.plugin.lang().text("progress." + frame.phase) + frame.counter());
            }
            if (frame.finished != 0 && now - frame.finished > TimeUnit.MILLISECONDS.toNanos(1400)) {
                iter.remove();
            } else if (current == null || frame.finished == 0 || current.finished != 0) {
                current = frame;
            }
        }
        Frame selected = current;
        var players = List.copyOf(Bukkit.getOnlinePlayers());
        this.visible.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        for (Player player : players) this.plugin.tasks().player(player, () -> this.render(player, selected));
        this.scheduled = !this.jobs.isEmpty();
        if (this.scheduled) this.plugin.tasks().globalLater(this::refresh, 5);
    }

    private void render(Player player, Frame frame) {
        UUID id = player.getUniqueId();
        if (this.stopped || frame == null || !player.hasPermission("craftenginerecipe.admin")) {
            BossBar bar = this.visible.remove(id);
            if (bar != null) player.hideBossBar(bar);
            return;
        }
        var lang = this.plugin.lang(player);
        var title = Component.text("CER", TextColor.color(0x68DED3))
                .append(Component.text("  ·  " + lang.text("progress." + frame.kind) + "  ", TextColor.color(0xE6F1FA)))
                .append(Component.text(lang.text("progress." + frame.phase) + frame.counter(), TextColor.color(0xA6C5DC)));
        BossBar.Color color = frame.finished == 0 ? BossBar.Color.BLUE
                : frame.phase.equals("done") ? BossBar.Color.GREEN : BossBar.Color.RED;
        BossBar bar = this.visible.get(id);
        float fraction = frame.percent() / 100f;
        if (bar == null) {
            bar = BossBar.bossBar(title, fraction, color, BossBar.Overlay.PROGRESS);
            this.visible.put(id, bar);
            player.showBossBar(bar);
        } else bar.name(title).progress(fraction).color(color);
    }

    public void close() {
        this.stopped = true;
        this.jobs.clear();
        for (var player : Bukkit.getOnlinePlayers()) {
            var bar = this.visible.remove(player.getUniqueId());
            if (bar != null) player.hideBossBar(bar);
        }
        this.visible.clear();
    }

    public static final class Job {
        private volatile Frame frame;
        private String loggedPhase;
        private int loggedBucket = -1;
        private Job(String kind, String phase) { this.frame = new Frame(kind, phase, 0, 0, 0); }
        public void update(String phase, int processed, int total) {
            this.frame = new Frame(this.frame.kind, phase, processed, total, 0);
        }
        public void finish(boolean success) {
            Frame before = this.frame;
            this.frame = new Frame(before.kind, success ? "done" : "failed",
                    success ? 1 : before.processed, success ? 1 : before.total, System.nanoTime());
        }
    }

    private record Frame(String kind, String phase, int processed, int total, long finished) {
        int percent() { return total <= 0 ? 0 : (int) Math.min(100, 100L * processed / total); }
        String counter() {
            if (phase.equals("done")) return "  100%";
            if (total <= 0) return "";
            return "  " + processed + "/" + total + "  ·  " + percent() + "%";
        }
    }
}
