package com.legendaxe;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LegendAxePlugin extends JavaPlugin implements TabExecutor {

    private final Map<String, AxeDefinition> axes = new LinkedHashMap<>();
    private NamespacedKey axeKey;

    private double globalMult = 1.0;
    private double pveMult = 1.0;
    private double pvpMult = 1.0;
    private double maxHit = 1000.0;
    private boolean skillHitsPlayers = true;
    private String packUrl = "";
    private String packSha1 = "";
    private boolean packForce = false;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        axeKey = new NamespacedKey(this, "axe_id");
        loadAll();

        getServer().getPluginManager().registerEvents(new AxeListener(this), this);
        var cmd = getCommand("legendaxe");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getLogger().info("도끼 " + axes.size() + "종 로드 완료");
    }

    // ───────────────────────── 설정 로드 ─────────────────────────

    public void loadAll() {
        reloadConfig();
        FileConfiguration c = getConfig();
        globalMult = c.getDouble("settings.global-damage-multiplier", 1.0);
        pveMult = c.getDouble("settings.pve-damage-multiplier", 1.0);
        pvpMult = c.getDouble("settings.pvp-damage-multiplier", 1.0);
        maxHit = c.getDouble("settings.max-damage-per-hit", 1000.0);
        skillHitsPlayers = c.getBoolean("settings.skill-hits-players", true);
        packUrl = c.getString("settings.resource-pack.url", "");
        packSha1 = c.getString("settings.resource-pack.sha1", "");
        packForce = c.getBoolean("settings.resource-pack.force", false);

        axes.clear();
        ConfigurationSection sec = c.getConfigurationSection("axes");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            try {
                axes.put(id, AxeDefinition.load(id, sec.getConfigurationSection(id)));
            } catch (Exception ex) {
                getLogger().warning("도끼 '" + id + "' 로드 실패: " + ex.getMessage());
            }
        }
    }

    public AxeDefinition axeOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(axeKey, PersistentDataType.STRING);
        return id == null ? null : axes.get(id);
    }

    /** 플레이어 인벤토리 안의 전설 도끼를 현재 config 수치로 갱신 */
    public void refresh(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            AxeDefinition def = axeOf(it);
            if (def != null) {
                def.apply(this, it);
                inv.setItem(i, it);
            }
        }
    }

    public void sendPack(Player p) {
        if (packUrl == null || packUrl.isBlank()) return;
        if (packSha1 == null || packSha1.isBlank()) p.setResourcePack(packUrl);
        else p.setResourcePack(packUrl, packSha1, packForce);
    }

    public static Component color(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s)
                .decoration(TextDecoration.ITALIC, false);
    }

    public NamespacedKey axeKey() { return axeKey; }
    public double globalMult() { return globalMult; }
    public double pveMult() { return pveMult; }
    public double pvpMult() { return pvpMult; }
    public double maxHit() { return maxHit; }
    public boolean skillHitsPlayers() { return skillHitsPlayers; }

    // ───────────────────────── 명령어 ─────────────────────────

    private void msg(CommandSender s, String text) {
        s.sendMessage(color("&6[LegendAxe] &f" + text));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("legendaxe.admin")) {
            msg(s, "&c권한이 없어요.");
            return true;
        }
        if (a.length == 0) {
            msg(s, "/laxe give <플레이어> <도끼> [개수]");
            msg(s, "/laxe list | info <도끼>");
            msg(s, "/laxe set <경로> <값>   예) set axes.inferno_axe.attack-damage 11");
            msg(s, "/laxe reload | refresh");
            return true;
        }

        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "list" -> msg(s, "등록된 도끼: &e" + String.join("&f, &e", axes.keySet()));

            case "give" -> {
                if (a.length < 3) { msg(s, "사용법: /laxe give <플레이어> <도끼> [개수]"); return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                AxeDefinition def = axes.get(a[2]);
                if (t == null) { msg(s, "&c접속 중인 플레이어가 아니에요."); return true; }
                if (def == null) { msg(s, "&c없는 도끼예요. /laxe list 로 확인해보세요."); return true; }
                int n = 1;
                if (a.length >= 4) {
                    try { n = Math.max(1, Math.min(36, Integer.parseInt(a[3]))); }
                    catch (NumberFormatException ex) { msg(s, "&c개수는 숫자로 입력해주세요."); return true; }
                }
                for (int i = 0; i < n; i++) {
                    t.getInventory().addItem(def.create(this)).values()
                            .forEach(left -> t.getWorld().dropItemNaturally(t.getLocation(), left));
                }
                msg(s, t.getName() + " 님에게 " + def.id + " x" + n + " 지급했어요.");
            }

            case "info" -> {
                if (a.length < 2 || !axes.containsKey(a[1])) { msg(s, "&c/laxe info <도끼>"); return true; }
                AxeDefinition d = axes.get(a[1]);
                msg(s, "&e" + d.id + " &7(" + d.material + ")");
                msg(s, "공격력 " + d.attackDamage + " / 공속 " + d.attackSpeed + " / 내구도 " + d.durability);
                msg(s, "점화 " + d.fireTicks + "틱, 감속 Lv" + (d.slowAmplifier + 1) + " " + d.slowTicks
                        + "틱, 빙결 " + d.freezeTicks + "틱, 흡혈 " + (int) (d.lifesteal * 100) + "%");
                msg(s, "번개 " + (int) (d.lightningChance * 100) + "% (+" + d.lightningBonusDamage + "), 추가 넉백 " + d.extraKnockback);
                msg(s, "스킬: " + (d.skillEnabled ? "ON" : "OFF") + " 쿨 " + d.cooldownSeconds + "초 / 반경 " + d.radius
                        + " / 데미지 " + d.skillDamage + " / 넉백 " + d.skillKnockback);
                msg(s, "서버 배율: 전체 x" + globalMult + ", PVE x" + pveMult + ", PVP x" + pvpMult + ", 상한 " + maxHit);
            }

            case "set" -> {
                if (a.length < 3) { msg(s, "사용법: /laxe set <경로> <값>"); return true; }
                String path = a[1];
                if (!getConfig().contains(path) || getConfig().isConfigurationSection(path)) {
                    msg(s, "&c없는 설정 경로예요. Tab 키로 자동완성을 써보세요.");
                    return true;
                }
                getConfig().set(path, parseValue(a[2]));
                saveConfig();
                loadAll();
                Bukkit.getOnlinePlayers().forEach(this::refresh);
                msg(s, "&a" + path + " = " + a[2] + " &f적용 완료 (접속 중인 유저의 도끼도 갱신됐어요)");
            }

            case "reload" -> {
                loadAll();
                Bukkit.getOnlinePlayers().forEach(this::refresh);
                msg(s, "&a리로드 완료! 도끼 " + axes.size() + "종");
            }

            case "refresh" -> {
                Bukkit.getOnlinePlayers().forEach(this::refresh);
                msg(s, "&a접속 중인 모든 유저의 도끼를 갱신했어요.");
            }

            default -> msg(s, "&c알 수 없는 명령이에요.");
        }
        return true;
    }

    private static Object parseValue(String v) {
        if (v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("false")) return false;
        try { return Integer.parseInt(v); } catch (NumberFormatException ignored) { }
        try { return Double.parseDouble(v); } catch (NumberFormatException ignored) { }
        return v;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("legendaxe.admin")) return out;

        if (a.length == 1) {
            out.addAll(List.of("give", "list", "info", "set", "reload", "refresh"));
        } else if (a.length == 2) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "give" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                case "info" -> out.addAll(axes.keySet());
                case "set" -> getConfig().getKeys(true).stream()
                        .filter(k -> !getConfig().isConfigurationSection(k))
                        .filter(k -> !k.contains("resource-pack"))
                        .forEach(out::add);
                default -> { }
            }
        } else if (a.length == 3) {
            if (a[0].equalsIgnoreCase("give")) out.addAll(axes.keySet());
            if (a[0].equalsIgnoreCase("set")) {
                Object cur = getConfig().get(a[1]);
                if (cur != null) out.add(String.valueOf(cur));
            }
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
