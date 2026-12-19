package com.legendaxe;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** config.yml 의 axes.<id> 하나를 읽어 둔 불변 데이터 + 아이템 생성/갱신 로직 */
public final class AxeDefinition {

    public final String id;
    public final Material material;
    public final String displayName;
    public final List<String> lore;
    public final String model;
    public final int durability;
    public final double attackDamage;
    public final double attackSpeed;
    public final Particle particle;

    // effects
    public final int fireTicks;
    public final int slowAmplifier;
    public final int slowTicks;
    public final int freezeTicks;
    public final double lifesteal;
    public final double lightningChance;
    public final double lightningBonusDamage;
    public final double extraKnockback;

    // skill
    public final boolean skillEnabled;
    public final double cooldownSeconds;
    public final double radius;
    public final double skillDamage;
    public final double skillKnockback;
    public final int foodCost;
    public final int durabilityCost;
    public final String skillSound;

    private AxeDefinition(String id, ConfigurationSection s) {
        this.id = id;
        Material m = Material.matchMaterial(s.getString("material", "NETHERITE_AXE"));
        if (m == null) throw new IllegalArgumentException("알 수 없는 material: " + s.getString("material"));
        this.material = m;
        this.displayName = s.getString("display-name", id);
        this.lore = s.getStringList("lore");
        this.model = s.getString("model", id);
        this.durability = s.getInt("durability", 0);
        this.attackDamage = s.getDouble("attack-damage", 8.0);
        this.attackSpeed = s.getDouble("attack-speed", 1.0);

        Particle p;
        try {
            p = Particle.valueOf(s.getString("particle", "CRIT").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            p = Particle.CRIT;
        }
        this.particle = p;

        ConfigurationSection e = s.getConfigurationSection("effects");
        if (e == null) e = s.createSection("effects");
        this.fireTicks = e.getInt("fire-ticks", 0);
        this.slowAmplifier = e.getInt("slow-amplifier", 0);
        this.slowTicks = e.getInt("slow-ticks", 0);
        this.freezeTicks = e.getInt("freeze-ticks", 0);
        this.lifesteal = e.getDouble("lifesteal", 0.0);
        this.lightningChance = e.getDouble("lightning-chance", 0.0);
        this.lightningBonusDamage = e.getDouble("lightning-bonus-damage", 0.0);
        this.extraKnockback = e.getDouble("extra-knockback", 0.0);

        ConfigurationSection k = s.getConfigurationSection("skill");
        if (k == null) k = s.createSection("skill");
        this.skillEnabled = k.getBoolean("enabled", true);
        this.cooldownSeconds = k.getDouble("cooldown-seconds", 10.0);
        this.radius = k.getDouble("radius", 4.0);
        this.skillDamage = k.getDouble("damage", 6.0);
        this.skillKnockback = k.getDouble("knockback", 1.0);
        this.foodCost = k.getInt("food-cost", 0);
        this.durabilityCost = k.getInt("durability-cost", 0);
        this.skillSound = k.getString("sound", "entity.player.attack.sweep");
    }

    public static AxeDefinition load(String id, ConfigurationSection s) {
        return new AxeDefinition(id, Objects.requireNonNull(s, "섹션이 비어 있어요"));
    }

    public ItemStack create(LegendAxePlugin plugin) {
        ItemStack item = new ItemStack(material);
        apply(plugin, item);
        return item;
    }

    /** 이미 가진 도끼에도 현재 config 수치를 다시 입혀요 (내구도 소모량은 유지). */
    public void apply(LegendAxePlugin plugin, ItemStack item) {
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(plugin.axeKey(), PersistentDataType.STRING, id);
            meta.displayName(LegendAxePlugin.color(displayName));
            meta.lore(buildLore());

            NamespacedKey modelKey = NamespacedKey.fromString("legendaxe:" + model);
            if (modelKey != null) meta.setItemModel(modelKey);

            // 바닐라 기본 수치(플레이어 기본 공격력 1, 공속 4)를 기준으로 '최종 수치'가 되도록 보정
            meta.setAttributeModifiers(null);
            meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                    new NamespacedKey(plugin, "attack_damage"), attackDamage - 1.0,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                    new NamespacedKey(plugin, "attack_speed"), attackSpeed - 4.0,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));

            if (durability > 0 && meta instanceof Damageable d) {
                d.setMaxDamage(durability);
            }
        });
    }

    private List<Component> buildLore() {
        List<Component> out = new ArrayList<>();
        for (String line : lore) {
            String t = line
                    .replace("{damage}", fmt(attackDamage))
                    .replace("{speed}", fmt(attackSpeed))
                    .replace("{durability}", String.valueOf(durability))
                    .replace("{cooldown}", fmt(cooldownSeconds))
                    .replace("{radius}", fmt(radius))
                    .replace("{skill_damage}", fmt(skillDamage))
                    .replace("{lifesteal}", fmt(lifesteal * 100.0));
            out.add(LegendAxePlugin.color(t));
        }
        return out;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
