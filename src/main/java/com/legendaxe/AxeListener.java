package com.legendaxe;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class AxeListener implements Listener {

    private final LegendAxePlugin plugin;
    private final Map<String, Long> cooldowns = new HashMap<>();
    /** 스킬이 직접 때리는 중인 플레이어 (일반 공격과 같은 파이프라인을 태우기 위한 표시) */
    private final Set<UUID> skillBusy = new HashSet<>();

    public AxeListener(LegendAxePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.refresh(e.getPlayer());
        plugin.sendPack(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        String prefix = e.getPlayer().getUniqueId() + ":";
        cooldowns.keySet().removeIf(k -> k.startsWith(prefix));
    }

    // ───────────────────────── 일반 공격 / 스킬 타격 공통 ─────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        if (!(e.getEntity() instanceof LivingEntity target)) return;
        boolean fromSkill = skillBusy.contains(p.getUniqueId());
        if (!fromSkill && e.getCause() != DamageCause.ENTITY_ATTACK) return;

        AxeDefinition def = plugin.axeOf(p.getInventory().getItemInMainHand());
        if (def == null) return;

        if (!p.hasPermission("legendaxe.use")) {
            e.setCancelled(true);
            p.sendActionBar(LegendAxePlugin.color("&c이 도끼를 사용할 권한이 없어요."));
            return;
        }

        // 1) 서버 밸런스 배율 + 번개 보너스 + 상한
        double dmg = e.getDamage();
        dmg *= plugin.globalMult();
        dmg *= (target instanceof Player) ? plugin.pvpMult() : plugin.pveMult();

        boolean lightning = def.lightningChance > 0
                && ThreadLocalRandom.current().nextDouble() < def.lightningChance;
        if (lightning) dmg += def.lightningBonusDamage;

        dmg = Math.min(dmg, plugin.maxHit());
        e.setDamage(dmg);

        // 2) 상태이상 / 이펙트
        if (def.fireTicks > 0) target.setFireTicks(Math.max(target.getFireTicks(), def.fireTicks));
        if (def.slowTicks > 0) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                    def.slowTicks, def.slowAmplifier, false, true, true));
        }
        if (def.freezeTicks > 0) target.setFreezeTicks(Math.max(target.getFreezeTicks(), def.freezeTicks));
        if (lightning) target.getWorld().strikeLightningEffect(target.getLocation());

        // 3) 흡혈
        if (def.lifesteal > 0) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            double cap = max == null ? 20.0 : max.getValue();
            p.setHealth(Math.min(cap, p.getHealth() + e.getFinalDamage() * def.lifesteal));
        }

        // 4) 추가 넉백 (다음 틱에 속도 가산)
        if (def.extraKnockback > 0 && !fromSkill) {
            Vector dir = target.getLocation().toVector().subtract(p.getLocation().toVector());
            dir.setY(0);
            if (dir.lengthSquared() > 0.0001) {
                final Vector kb = dir.normalize().multiply(def.extraKnockback).setY(0.15);
                Bukkit.getScheduler().runTask(plugin, () -> target.setVelocity(target.getVelocity().add(kb)));
            }
        }

        // 5) 타격 파티클
        target.getWorld().spawnParticle(def.particle, target.getLocation().add(0, 1, 0),
                14, 0.3, 0.4, 0.3, 0.03);
    }

    // ───────────────────────── 우클릭 스킬: 회전베기 ─────────────────────────

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;

        Player p = e.getPlayer();
        AxeDefinition def = plugin.axeOf(p.getInventory().getItemInMainHand());
        if (def == null || !def.skillEnabled) return;

        // 상자/문 등 상호작용 블록은 방해하지 않기 (웅크리면 스킬 사용)
        if (act == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;

        if (!p.hasPermission("legendaxe.use")) return;

        // 통나무 껍질 벗기기 방지
        e.setCancelled(true);

        long now = System.currentTimeMillis();
        String key = p.getUniqueId() + ":" + def.id;
        long ready = cooldowns.getOrDefault(key, 0L);
        if (now < ready) {
            p.sendActionBar(LegendAxePlugin.color(String.format("&7쿨타임 &e%.1f초", (ready - now) / 1000.0)));
            return;
        }
        if (def.foodCost > 0) {
            if (p.getFoodLevel() <= def.foodCost) {
                p.sendActionBar(LegendAxePlugin.color("&c허기가 부족해서 스킬을 쓸 수 없어요."));
                return;
            }
            p.setFoodLevel(p.getFoodLevel() - def.foodCost);
        }
        cooldowns.put(key, now + (long) (def.cooldownSeconds * 1000));

        castWhirlwind(p, def);
        damageHeldItem(p, def.durabilityCost);
    }

    private void castWhirlwind(Player p, AxeDefinition def) {
        World w = p.getWorld();
        Location loc = p.getLocation();
        double r2 = def.radius * def.radius;

        // 이펙트: 바닥 링 + 휘두르기
        for (int i = 0; i < 48; i++) {
            double ang = 2 * Math.PI * i / 48.0;
            for (double r = 1.0; r <= def.radius; r += 1.0) {
                w.spawnParticle(def.particle,
                        loc.getX() + Math.cos(ang) * r, loc.getY() + 0.3, loc.getZ() + Math.sin(ang) * r,
                        1, 0, 0, 0, 0);
            }
        }
        w.spawnParticle(Particle.SWEEP_ATTACK, loc.clone().add(0, 1, 0), 1);
        w.playSound(loc, def.skillSound, SoundCategory.PLAYERS, 1.0f, 1.0f);

        // 타격
        skillBusy.add(p.getUniqueId());
        try {
            for (Entity en : p.getNearbyEntities(def.radius, def.radius, def.radius)) {
                if (!(en instanceof LivingEntity t) || en instanceof ArmorStand) continue;
                if (t.getLocation().distanceSquared(loc) > r2) continue;
                if (t instanceof Player && !plugin.skillHitsPlayers()) continue;

                t.setNoDamageTicks(0);
                t.damage(def.skillDamage, p);

                Vector dir = t.getLocation().toVector().subtract(loc.toVector()).setY(0);
                if (dir.lengthSquared() > 0.0001) {
                    Vector kb = dir.normalize().multiply(def.skillKnockback).setY(0.35);
                    t.setVelocity(t.getVelocity().add(kb));
                }
            }
        } finally {
            skillBusy.remove(p.getUniqueId());
        }
    }

    private void damageHeldItem(Player p, int amount) {
        if (amount <= 0) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!(hand.getItemMeta() instanceof Damageable d)) return;

        int max = d.hasMaxDamage() ? d.getMaxDamage() : hand.getType().getMaxDurability();
        int now = d.getDamage() + amount;
        if (max > 0 && now >= max) {
            p.getInventory().setItemInMainHand(null);
            p.getWorld().playSound(p.getLocation(), "entity.item.break", SoundCategory.PLAYERS, 1f, 1f);
            return;
        }
        d.setDamage(now);
        hand.setItemMeta(d);
        p.getInventory().setItemInMainHand(hand);
    }
}
