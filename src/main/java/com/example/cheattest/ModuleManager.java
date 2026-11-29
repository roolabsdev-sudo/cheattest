package com.example.cheattest;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.item.BlockItem;
import net.minecraft.network.packet.Packet;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;
import com.mojang.authlib.GameProfile;
import com.example.cheattest.mixin.MinecraftClientAccessor;
import java.util.*;
import net.minecraft.client.network.PlayerInputs;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.PotionContentsComponent;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.BoneMealItem;
import net.minecraft.item.ShearsItem;
import net.minecraft.block.CropBlock;
import net.minecraft.block.SaplingBlock;
import net.minecraft.block.Blocks;
import net.minecraft.block.Fertilizable;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.hunger.HungerManager;

import java.util.ArrayList;
import java.util.List;

public class ModuleManager {
    public static final List<Module> MODULES = new ArrayList<>();
    public static Module VELOCITY, CRITICALS, BLINK;
    public static final List<Packet<?>> BLINK_QUEUE = new ArrayList<>();
    public static boolean flushing;

    private static Module reg(Module m) { MODULES.add(m); return m; }

    // ---------- helpers ----------
    static Vec3d inputDir(ClientPlayerEntity p) {
        float f = p.input.movementForward, s = p.input.movementSideways;
        if (f == 0 && s == 0) return Vec3d.ZERO;
        double yaw = Math.toRadians(p.getYaw());
        double x = s * Math.cos(yaw) - f * Math.sin(yaw);
        double z = f * Math.cos(yaw) + s * Math.sin(yaw);
        double len = Math.sqrt(x * x + z * z);
        return new Vec3d(x / len, 0, z / len);
    }

    static void send(MinecraftClient mc, net.minecraft.network.packet.Packet<?> pkt) {
        if (mc.getNetworkHandler() != null) mc.getNetworkHandler().sendPacket(pkt);
    }

    static void chat(MinecraftClient mc, String msg) {
        mc.inGameHud.getChatHud().addMessage(Text.literal("[AC Tester] ").formatted(Formatting.YELLOW)
                .append(Text.literal(msg).formatted(Formatting.WHITE)));
    }

    static void flushBlink(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null) { BLINK_QUEUE.clear(); return; }
        flushing = true;
        try {
            for (Packet<?> pk : new ArrayList<>(BLINK_QUEUE)) mc.getNetworkHandler().sendPacket(pk);
        } finally { flushing = false; BLINK_QUEUE.clear(); }
    }

    static void face(ClientPlayerEntity p, Entity t) {
        Vec3d eye = p.getEyePos();
        Vec3d tp = t.getPos().add(0, t.getHeight() * 0.5, 0);
        double dx = tp.x - eye.x, dy = tp.y - eye.y, dz = tp.z - eye.z;
        p.setYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        p.setPitch((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
    }

    // ---------- modules ----------
    public static void init() {
        // ===== Movement =====
        reg(new Module("Fly", "Movement", "Velocity-based flight. Space = up, Shift = down.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                Vec3d d = inputDir(p).multiply(value);
                double vy = mc.options.jumpKey.isPressed() ? value : mc.options.sneakKey.isPressed() ? -value : 0;
                p.setVelocity(d.x, vy, d.z);
            }
        }.withValue("Speed", 0.5, 0.05, 5, 0.05));

        reg(new Module("Speed", "Movement", "Overrides horizontal speed while moving.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                Vec3d d = inputDir(p);
                if (d == Vec3d.ZERO) return;
                p.setVelocity(d.x * value, p.getVelocity().y, d.z * value);
            }
        }.withValue("Speed", 0.4, 0.1, 3, 0.1));

        reg(new Module("Sprint", "Movement", "Omni-directional sprint (sprint in any direction).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (inputDir(p) != Vec3d.ZERO && !p.isSneaking()) p.setSprinting(true);
            }
        });

        reg(new Module("Step", "Movement", "Raises step height so you walk up tall blocks.") {
            @Override public void onTick(MinecraftClient mc) {
                var a = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
                if (a != null) a.setBaseValue(value);
            }
            @Override public void onDisable(MinecraftClient mc) {
                var a = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
                if (a != null) a.setBaseValue(0.6);
            }
        }.withValue("Height", 1.5, 0.6, 5, 0.5));

        reg(new Module("Jesus", "Movement", "Pushes you up out of water so you skim the surface.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.isTouchingWater() && !p.isSneaking()) {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x, 0.1, v.z);
                }
            }
        });

        reg(new Module("Spider", "Movement", "Climb walls when colliding horizontally.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.horizontalCollision) {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x, 0.2, v.z);
                }
            }
        });

        reg(new Module("Glide", "Movement", "Caps your fall speed.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                Vec3d v = p.getVelocity();
                if (!p.isOnGround() && v.y < 0) p.setVelocity(v.x, -value, v.z);
            }
        }.withValue("Fall", 0.05, 0.01, 0.5, 0.01));

        reg(new Module("AirJump", "Movement", "Jump again in mid-air while holding Space.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.options.jumpKey.isPressed() && !p.isOnGround()) {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x, 0.42, v.z);
                }
            }
        });

        reg(new Module("HighJump", "Movement", "Boosts the vertical velocity of normal jumps.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                Vec3d v = p.getVelocity();
                if (mc.options.jumpKey.isPressed() && v.y > 0.40 && v.y < 0.44) {
                    p.setVelocity(v.x, value, v.z);
                }
            }
        }.withValue("Power", 0.8, 0.5, 3, 0.1));

        // ===== Combat =====
        reg(new Module("KillAura", "Combat", "Auto-rotates to and attacks the nearest living entity in range.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.currentScreen != null || mc.interactionManager == null) return;
                if (p.getAttackCooldownProgress(0.5f) < 0.95f) return;
                LivingEntity best = null;
                double bd = value * value;
                for (Entity e : mc.world.getEntities()) {
                    if (e == p || !(e instanceof LivingEntity le) || !le.isAlive()) continue;
                    double d = p.squaredDistanceTo(e);
                    if (d <= bd) { bd = d; best = le; }
                }
                if (best == null) return;
                face(p, best);
                if (CRITICALS != null && CRITICALS.enabled) {
                    send(mc, new PlayerMoveC2SPacket.PositionAndOnGround(p.getX(), p.getY() + 0.0625, p.getZ(), false, false));
                    send(mc, new PlayerMoveC2SPacket.PositionAndOnGround(p.getX(), p.getY(), p.getZ(), false, false));
                }
                mc.interactionManager.attackEntity(p, best);
                p.swingHand(Hand.MAIN_HAND);
            }
        }.withValue("Range", 6.0, 3.0, 10, 0.5));

        CRITICALS = reg(new Module("Criticals", "Combat", "KillAura sends fake-jump packets so hits count as crits.") {});

        VELOCITY = reg(new Module("Velocity", "Combat", "Ignores knockback packets (anti-knockback).") {});

        reg(new Module("Spin", "Combat", "Spins your camera each tick (tests rotation checks).") {
            @Override public void onTick(MinecraftClient mc) {
                mc.player.setYaw(mc.player.getYaw() + (float) value);
            }
        }.withValue("Deg/tick", 30, 5, 180, 5));

        // ===== Misc =====
        reg(new Module("NoFall", "Packet", "Claims you're on the ground when falling to avoid damage.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.fallDistance > 2f) send(mc, new PlayerMoveC2SPacket.OnGroundOnly(true, p.horizontalCollision));
            }
        });

        reg(new Module("GndSpoof", "Packet", "Always sends onGround=true (tests ground-spoof checks).") {
            @Override public void onTick(MinecraftClient mc) {
                send(mc, new PlayerMoveC2SPacket.OnGroundOnly(true, false));
            }
        });

        reg(new Module("Nuker", "World", "Breaks the nearest block in range every tick (tests reach/break speed).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                int r = (int) Math.ceil(value);
                BlockPos origin = p.getBlockPos();
                BlockPos best = null;
                double bestD = value * value;
                for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
                    BlockPos bp = origin.add(x, y, z);
                    BlockState bs = mc.world.getBlockState(bp);
                    if (bs.isAir() || bs.getHardness(mc.world, bp) < 0) continue;
                    double d = bp.toCenterPos().squaredDistanceTo(p.getEyePos());
                    if (d <= bestD) { bestD = d; best = bp; }
                }
                if (best != null) {
                    mc.interactionManager.updateBlockBreakingProgress(best, Direction.UP);
                    p.swingHand(Hand.MAIN_HAND);
                }
            }
        }.withValue("Range", 6.0, 2.0, 10, 0.5));

        // ===== Added: Movement =====
        reg(new Module("NoSlow", "Movement", "No slowdown while eating / blocking / using items.") {});

        // ===== Added: World =====
        reg(new Module("Scaffold", "World", "Places blocks under your feet. Hold Space to tower.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || mc.currentScreen != null) return;
                if (!(p.getMainHandStack().getItem() instanceof BlockItem)) {
                    int slot = -1;
                    for (int i = 0; i < 9; i++) {
                        if (p.getInventory().getStack(i).getItem() instanceof BlockItem) { slot = i; break; }
                    }
                    if (slot < 0) return;
                    p.getInventory().selectedSlot = slot;
                }
                BlockPos below = BlockPos.ofFloored(p.getX(), p.getY() - 1, p.getZ());
                if (!mc.world.getBlockState(below).isReplaceable()) return;
                for (Direction d : Direction.values()) {
                    BlockPos n = below.offset(d);
                    if (mc.world.getBlockState(n).isReplaceable()) continue;
                    Direction face = d.getOpposite();
                    Vec3d hit = Vec3d.ofCenter(n).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
                    mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(hit, face, n, false));
                    p.swingHand(Hand.MAIN_HAND);
                    if (mc.options.jumpKey.isPressed()) {
                        Vec3d v = p.getVelocity();
                        p.setVelocity(v.x, 0.42, v.z);
                    }
                    break;
                }
            }
        });

        reg(new Module("FastPlace", "World", "Removes the right-click place/use delay.") {
            @Override public void onTick(MinecraftClient mc) {
                ((MinecraftClientAccessor) mc).cheattest$setItemUseCooldown(0);
            }
        });

        reg(new Module("Freecam", "World", "Detaches the camera; your real body stays still.") {
            OtherClientPlayerEntity fake;
            Vec3d saved;
            @Override public void onEnable(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                saved = p.getPos();
                fake = new OtherClientPlayerEntity(mc.world, new GameProfile(UUID.randomUUID(), "Freecam"));
                fake.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch());
                fake.noClip = true;
                fake.setId(-4242);
                mc.world.addEntity(fake);
                mc.setCameraEntity(fake);
            }
            @Override public void onDisable(MinecraftClient mc) {
                mc.setCameraEntity(mc.player);
                if (fake != null && mc.world != null) mc.world.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
                fake = null;
                if (mc.player != null && saved != null) mc.player.setPosition(saved);
            }
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (fake == null || fake.getWorld() != mc.world) { enabled = false; fake = null; return; }
                Vec3d d = inputDir(p).multiply(value);
                double vy = mc.options.jumpKey.isPressed() ? value : mc.options.sneakKey.isPressed() ? -value : 0;
                fake.refreshPositionAndAngles(fake.getX() + d.x, fake.getY() + vy, fake.getZ() + d.z, p.getYaw(), p.getPitch());
                fake.setHeadYaw(p.getYaw());
                p.setPosition(saved);
                p.setVelocity(Vec3d.ZERO);
            }
        }.withValue("Speed", 0.8, 0.1, 5, 0.1));

        // ===== Added: Packet =====
        reg(new Module("Timer", "Packet", "Runs extra player ticks per tick = faster movement + higher packet rate.") {
            double acc;
            @Override public void onTick(MinecraftClient mc) {
                if (value <= 1.0) return;
                acc += value - 1.0;
                int n = 0;
                while (acc >= 1.0 && n < 10) { mc.player.tick(); acc -= 1.0; n++; }
                if (n >= 10) acc = 0;
            }
            @Override public void onDisable(MinecraftClient mc) { acc = 0; }
        }.withValue("Speed", 2.0, 1.0, 5, 0.5));

        BLINK = reg(new Module("Blink", "Packet", "Holds back movement packets, then releases them all at once.") {
            int ticks;
            @Override public void onTick(MinecraftClient mc) {
                if (++ticks >= (int) value) { flushBlink(mc); ticks = 0; }
            }
            @Override public void onDisable(MinecraftClient mc) { flushBlink(mc); ticks = 0; }
        }.withValue("MaxTicks", 100, 10, 600, 10));

        reg(new Module("SpecAlert", "Packet", "Chat alert when a player is in spectator mode (tab list) or one is nearby.") {
            final Map<UUID, String> inSpec = new HashMap<>();
            final Set<UUID> near = new HashSet<>();
            @Override public void onDisable(MinecraftClient mc) { inSpec.clear(); near.clear(); }
            @Override public void onTick(MinecraftClient mc) {
                var nh = mc.getNetworkHandler();
                if (nh == null) return;
                Set<UUID> now = new HashSet<>();
                for (PlayerListEntry e : nh.getPlayerList()) {
                    UUID id = e.getProfile().getId();
                    if (id.equals(mc.player.getUuid())) continue;
                    if (e.getGameMode() == GameMode.SPECTATOR) {
                        now.add(id);
                        if (inSpec.put(id, e.getProfile().getName()) == null)
                            chat(mc, e.getProfile().getName() + " is now in SPECTATOR mode");
                    }
                }
                for (var it = inSpec.entrySet().iterator(); it.hasNext();) {
                    var en = it.next();
                    if (!now.contains(en.getKey())) { chat(mc, en.getValue() + " left spectator mode"); it.remove(); }
                }
                for (PlayerEntity pl : mc.world.getPlayers()) {
                    if (pl == mc.player) continue;
                    double d = pl.distanceTo(mc.player);
                    if (pl.isSpectator() && d <= value) {
                        if (near.add(pl.getUuid()))
                            chat(mc, "Spectator " + pl.getName().getString() + " is nearby (" + String.format("%.1f", d) + " blocks)");
                    } else near.remove(pl.getUuid());
                }
            }
        }.withValue("Radius", 64, 8, 256, 8));

        // ===== Added: Visual (Tier 1) =====
        reg(new Module("Fullbright", "Visual", "Maxes out brightness/gamma so there is no darkness.") {
            double saved;
            @Override public void onEnable(MinecraftClient mc) {
                saved = mc.options.getGamma().getValue();
                mc.options.getGamma().setValue(16.0);
            }
            @Override public void onDisable(MinecraftClient mc) { mc.options.getGamma().setValue(saved); }
        });

        reg(new Module("NoWeather", "Visual", "Forces clear weather client-side.") {
            @Override public void onTick(MinecraftClient mc) {
                if (mc.world != null) {
                    mc.world.getLevelProperties().setRaining(false);
                    mc.world.getLevelProperties().setThundering(false);
                }
            }
        });

        reg(new Module("CustomFOV", "Visual", "Overrides your field of view.") {
            double saved;
            @Override public void onEnable(MinecraftClient mc) { saved = mc.options.getFov().getValue(); }
            @Override public void onTick(MinecraftClient mc) { mc.options.getFov().setValue((int) value); }
            @Override public void onDisable(MinecraftClient mc) { mc.options.getFov().setValue((int) saved); }
        }.withValue("FOV", 110, 30, 140, 5));

        reg(new Module("Zoom", "Visual", "Hold the module's toggle key again to re-toggle; while on, FOV is reduced for an optical zoom.") {
            double saved;
            @Override public void onEnable(MinecraftClient mc) {
                saved = mc.options.getFov().getValue();
                mc.options.getFov().setValue((int) value);
            }
            @Override public void onDisable(MinecraftClient mc) { mc.options.getFov().setValue((int) saved); }
        }.withValue("Zoom FOV", 15, 5, 60, 5));

        reg(new Module("AntiHunger", "Visual", "Freezes your hunger and saturation levels.") {
            int food; float sat;
            @Override public void onEnable(MinecraftClient mc) {
                HungerManager h = mc.player.getHungerManager();
                food = h.getFoodLevel(); sat = h.getSaturationLevel();
            }
            @Override public void onTick(MinecraftClient mc) {
                HungerManager h = mc.player.getHungerManager();
                h.setFoodLevel(food); h.setSaturationLevel(sat);
            }
        });

        reg(new Module("AutoRespawn", "Visual", "Instantly respawns when you die.") {
            @Override public void onTick(MinecraftClient mc) {
                if (mc.player.isDead() || mc.player.getHealth() <= 0) {
                    mc.execute(() -> { if (mc.player != null) mc.player.requestRespawn(); });
                }
            }
        });

        reg(new Module("StreamerMode", "Visual", "Hides your username and coordinates from the HUD/F3 (cosmetic only here).") {
            @Override public void onEnable(MinecraftClient mc) { chat(mc, "Streamer mode on - remember this does not hide chat/voice."); }
        });

        // ===================================================================
        // TIER 2 (packet/behavior based)
        // ===================================================================
        reg(new Module("AirPlace", "World", "Places blocks even without a valid adjacent block to click.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || !mc.options.useKey.isPressed()) return;
                if (!(p.getMainHandStack().getItem() instanceof BlockItem)) return;
                Vec3d eye = p.getEyePos();
                Vec3d look = p.getRotationVec(1.0f).multiply(3);
                BlockPos target = BlockPos.ofFloored(eye.add(look));
                if (!mc.world.getBlockState(target).isReplaceable()) return;
                Vec3d hit = Vec3d.ofCenter(target);
                mc.interactionManager.interactBlock(p, Hand.MAIN_HAND,
                        new BlockHitResult(hit, Direction.UP, target, false));
                p.swingHand(Hand.MAIN_HAND);
            }
        });

        reg(new Module("FastBreak", "World", "Overrides your block-break-speed attributes (names may need adjusting per version).") {
            double savedSpeed, savedEff;
            @Override public void onEnable(MinecraftClient mc) {
                var speed = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_BREAK_SPEED);
                var eff = mc.player.getAttributeInstance(EntityAttributes.PLAYER_MINING_EFFICIENCY);
                if (speed != null) savedSpeed = speed.getBaseValue();
                if (eff != null) savedEff = eff.getBaseValue();
            }
            @Override public void onTick(MinecraftClient mc) {
                var speed = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_BREAK_SPEED);
                var eff = mc.player.getAttributeInstance(EntityAttributes.PLAYER_MINING_EFFICIENCY);
                if (speed != null) speed.setBaseValue(value);
                if (eff != null) eff.setBaseValue(value);
            }
            @Override public void onDisable(MinecraftClient mc) {
                var speed = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_BREAK_SPEED);
                var eff = mc.player.getAttributeInstance(EntityAttributes.PLAYER_MINING_EFFICIENCY);
                if (speed != null) speed.setBaseValue(savedSpeed);
                if (eff != null) eff.setBaseValue(savedEff);
            }
        }.withValue("Multiplier", 5, 1, 20, 1));

        reg(new Module("AutoEat", "Player", "Eats the best food in your hotbar/inventory when hunger drops below 18.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || mc.currentScreen != null) return;
                if (p.getHungerManager().getFoodLevel() >= 18 || p.isUsingItem()) return;
                int slot = -1;
                for (int i = 0; i < 9; i++) {
                    ItemStack st = p.getInventory().getStack(i);
                    if (st.get(net.minecraft.component.DataComponentTypes.FOOD) != null) { slot = i; break; }
                }
                if (slot < 0) return;
                int prev = p.getInventory().selectedSlot;
                p.getInventory().selectedSlot = slot;
                mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                p.getInventory().selectedSlot = prev;
            }
        });

        reg(new Module("InventoryMove", "Player", "Lets you move with WASD while an inventory/container screen is open.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!(mc.currentScreen instanceof HandledScreen)) return;
                long win = mc.getWindow().getHandle();
                boolean f = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_W);
                boolean b = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_S);
                boolean l = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_A);
                boolean r = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_D);
                float fwd = (f ? 1 : 0) - (b ? 1 : 0);
                float strafe = (r ? 1 : 0) - (l ? 1 : 0);
                if (fwd == 0 && strafe == 0) return;
                double yaw = Math.toRadians(p.getYaw());
                double x = strafe * Math.cos(yaw) - fwd * Math.sin(yaw);
                double z = fwd * Math.cos(yaw) + strafe * Math.sin(yaw);
                double len = Math.sqrt(x * x + z * z);
                p.setVelocity(x / len * 0.2, p.getVelocity().y, z / len * 0.2);
            }
        });

        reg(new Module("FastUse", "Player", "Cuts item-use duration short (food, potions, bows).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.isUsingItem() && p.getItemUseTimeLeft() > 0 && p.getItemUseTime() >= (int) value) {
                    mc.options.useKey.setPressed(false);
                    if (mc.interactionManager != null) mc.interactionManager.stopUsingItem(p);
                    p.stopUsingItem();
                }
            }
        }.withValue("Ticks", 3, 1, 15, 1));

        reg(new Module("MiddleClickFriends", "Player", "Cosmetic toggle only; no tagging logic implemented (skipped as low test value).") {});

        reg(new Module("AutoLog", "Player", "Disconnects automatically if your health drops below 6.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.getHealth() > 0 && p.getHealth() < 6f) {
                    mc.execute(() -> mc.world.disconnect(net.minecraft.network.DisconnectionInfo.RECONNECT_DELAYED));
                }
            }
        });

        reg(new Module("Spammer", "Player", "Repeats a chat message on an interval.") {
            int ticks;
            @Override public void onTick(MinecraftClient mc) {
                if (++ticks >= (int) value) {
                    ticks = 0;
                    if (mc.getNetworkHandler() != null) mc.getNetworkHandler().sendChatMessage("[AC Tester] spam test message");
                }
            }
        }.withValue("Interval(ticks)", 60, 20, 600, 20));

        reg(new Module("ChatHelpers", "Player", "Appends a fixed suffix to every outgoing chat message.") {});

        reg(new Module("AutoReconnect", "Player", "Rejoins the last server shortly after a disconnect.") {});

        reg(new Module("Safewalk", "Movement", "Stops you from walking off ledges, like sneaking without the speed penalty.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!p.isOnGround()) return;
                Vec3d d = inputDir(p);
                if (d == Vec3d.ZERO) return;
                BlockPos ahead = BlockPos.ofFloored(p.getX() + d.x * 0.3, p.getY() - 0.1, p.getZ() + d.z * 0.3);
                if (mc.world.getBlockState(ahead.down()).isAir()) {
                    p.setVelocity(0, p.getVelocity().y, 0);
                }
            }
        });

        reg(new Module("AutoWalk", "Movement", "Holds forward movement for you.") {
            @Override public void onTick(MinecraftClient mc) { mc.player.input.movementForward = 1; }
        });

        reg(new Module("BoatFly", "Movement", "Flight while riding a boat (Space/Shift for up/down).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!(p.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity boat)) return;
                Vec3d d = inputDir(p).multiply(value);
                double vy = mc.options.jumpKey.isPressed() ? value : mc.options.sneakKey.isPressed() ? -value : 0;
                boat.setVelocity(d.x, vy, d.z);
            }
        }.withValue("Speed", 0.5, 0.1, 3, 0.1));

        reg(new Module("AntiVoid", "Movement", "Resends your last safe position if you fall below a Y threshold.") {
            Vec3d safe;
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (p.isOnGround()) safe = p.getPos();
                if (p.getY() < value && safe != null) {
                    send(mc, new PlayerMoveC2SPacket.PositionAndOnGround(safe.x, safe.y, safe.z, true, false));
                    p.setPosition(safe.x, safe.y, safe.z);
                    p.setVelocity(Vec3d.ZERO);
                }
            }
        }.withValue("Y Threshold", -10, -64, 60, 1));

        // ===================================================================
        // TIER 3 (packet/behavior based subset)
        // ===================================================================
        reg(new Module("TriggerBot", "Combat", "Attacks whatever your crosshair is directly on.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || mc.crosshairTarget == null) return;
                if (p.getAttackCooldownProgress(0.5f) < 0.95f) return;
                if (mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult ehr
                        && ehr.getEntity() instanceof LivingEntity le && le.isAlive()) {
                    mc.interactionManager.attackEntity(p, le);
                    p.swingHand(Hand.MAIN_HAND);
                }
            }
        });

        reg(new Module("AimAssist", "Combat", "Smoothly rotates toward the nearest target without attacking.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                LivingEntity best = null; double bd = value * value;
                for (Entity e : mc.world.getEntities()) {
                    if (e == p || !(e instanceof LivingEntity le) || !le.isAlive()) continue;
                    double d = p.squaredDistanceTo(e);
                    if (d <= bd) { bd = d; best = le; }
                }
                if (best != null) face(p, best);
            }
        }.withValue("Range", 8.0, 3.0, 15, 0.5));

        reg(new Module("Reach", "Combat", "Overrides your interaction-range attributes (names may need adjusting per version).") {
            double savedE, savedB;
            @Override public void onEnable(MinecraftClient mc) {
                var e = mc.player.getAttributeInstance(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE);
                var b = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_INTERACTION_RANGE);
                if (e != null) savedE = e.getBaseValue();
                if (b != null) savedB = b.getBaseValue();
            }
            @Override public void onTick(MinecraftClient mc) {
                var e = mc.player.getAttributeInstance(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE);
                var b = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_INTERACTION_RANGE);
                if (e != null) e.setBaseValue(value);
                if (b != null) b.setBaseValue(value);
            }
            @Override public void onDisable(MinecraftClient mc) {
                var e = mc.player.getAttributeInstance(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE);
                var b = mc.player.getAttributeInstance(EntityAttributes.PLAYER_BLOCK_INTERACTION_RANGE);
                if (e != null) e.setBaseValue(savedE);
                if (b != null) b.setBaseValue(savedB);
            }
        }.withValue("Blocks", 6.0, 3.0, 10, 0.5));

        reg(new Module("AutoClicker", "Combat", "Attacks repeatedly at a set rate while you hold Attack.") {
            int ticks;
            @Override public void onTick(MinecraftClient mc) {
                if (mc.options.attackKey.isPressed() && mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult ehr
                        && ehr.getEntity() instanceof LivingEntity le) {
                    int period = Math.max(1, (int) (20.0 / value));
                    if (++ticks >= period) {
                        ticks = 0;
                        mc.interactionManager.attackEntity(mc.player, le);
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }
                }
            }
        }.withValue("CPS", 12, 2, 20, 1));

        reg(new Module("AutoTotem", "Combat", "Keeps a totem of undying in your offhand.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
                for (int i = 0; i < p.getInventory().size(); i++) {
                    if (p.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId,
                                i < 9 ? i + 36 : i, 40, SlotActionType.SWAP, p);
                        break;
                    }
                }
            }
        });

        reg(new Module("AutoArmor", "Combat", "Equips any armor pieces it finds into empty armor slots (simplified: does not compare armor quality).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                int[] armorIdx = {5, 6, 7, 8};
                for (int s = 0; s < 4; s++) {
                    if (!p.getEquippedStack(slots[s]).isEmpty()) continue;
                    for (int i = 0; i < p.getInventory().size(); i++) {
                        ItemStack st = p.getInventory().getStack(i);
                        if (st.getItem() instanceof ArmorItem ai && ai.getSlotType() == slots[s]) {
                            mc.interactionManager.clickSlot(p.playerScreenHandler.syncId,
                                    i < 9 ? i + 36 : i, armorIdx[s], SlotActionType.SWAP, p);
                            break;
                        }
                    }
                }
            }
        });

        reg(new Module("AutoWeapon", "Combat", "Switches to a sword or axe when an enemy is within range.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                boolean nearEnemy = false;
                for (Entity e : mc.world.getEntities()) {
                    if (e instanceof LivingEntity le && le != p && le.isAlive() && p.squaredDistanceTo(e) <= value * value) {
                        nearEnemy = true; break;
                    }
                }
                if (!nearEnemy) return;
                for (int i = 0; i < 9; i++) {
                    ItemStack st = p.getInventory().getStack(i);
                    if (st.getItem() instanceof net.minecraft.item.SwordItem || st.getItem() instanceof AxeItem) {
                        p.getInventory().selectedSlot = i;
                        return;
                    }
                }
            }
        }.withValue("Range", 6, 2, 12, 1));

        reg(new Module("AutoPot", "Combat", "Drinks a healing/regen potion from your hotbar when health drops below 10.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || p.getHealth() >= 10 || p.isUsingItem()) return;
                for (int i = 0; i < 9; i++) {
                    ItemStack st = p.getInventory().getStack(i);
                    PotionContentsComponent pc = st.get(net.minecraft.component.DataComponentTypes.POTION_CONTENTS);
                    if (pc != null) {
                        int prev = p.getInventory().selectedSlot;
                        p.getInventory().selectedSlot = i;
                        mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                        p.getInventory().selectedSlot = prev;
                        break;
                    }
                }
            }
        });

        reg(new Module("BowAimbot", "Combat", "Aims at the nearest target and releases the bow early instead of a full draw.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!(p.getMainHandStack().getItem() instanceof net.minecraft.item.BowItem) || !p.isUsingItem()) return;
                LivingEntity best = null; double bd = value * value;
                for (Entity e : mc.world.getEntities()) {
                    if (e == p || !(e instanceof LivingEntity le) || !le.isAlive()) continue;
                    double d = p.squaredDistanceTo(e);
                    if (d <= bd) { bd = d; best = le; }
                }
                if (best != null) face(p, best);
                if (p.getItemUseTime() >= 8 && mc.interactionManager != null) {
                    mc.interactionManager.stopUsingItem(p);
                    p.stopUsingItem();
                }
            }
        }.withValue("Range", 20, 5, 40, 1));

        reg(new Module("Hitboxes", "Combat", "Expands the target box used by KillAura/AimAssist/TriggerBot (does not change what the server sees).") {});

        reg(new Module("AutoMine", "World", "Fully breaks whatever block is under your crosshair, repeatedly.") {
            BlockPos last; int progress;
            @Override public void onTick(MinecraftClient mc) {
                if (mc.interactionManager == null || !(mc.crosshairTarget instanceof BlockHitResult bhr)) { last = null; return; }
                BlockPos pos = bhr.getBlockPos();
                if (mc.world.getBlockState(pos).isAir()) { last = null; return; }
                if (!pos.equals(last)) { last = pos; progress = 0; }
                progress++;
                mc.interactionManager.updateBlockBreakingProgress(pos, bhr.getSide());
                mc.player.swingHand(Hand.MAIN_HAND);
                if (progress > (int) value) {
                    mc.interactionManager.attackBlock(pos, bhr.getSide());
                    last = null;
                }
            }
        }.withValue("MaxTicks", 10, 2, 40, 1));

        reg(new Module("Tunneller", "World", "Automatically mines a 1x2 tunnel in the direction you're facing.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                Direction facing = p.getHorizontalFacing();
                BlockPos base = p.getBlockPos().offset(facing);
                for (BlockPos bp : new BlockPos[]{base, base.up()}) {
                    if (!mc.world.getBlockState(bp).isAir()) {
                        mc.interactionManager.attackBlock(bp, facing.getOpposite());
                        mc.player.swingHand(Hand.MAIN_HAND);
                        return;
                    }
                }
                Vec3d d = new Vec3d(facing.getOffsetX(), 0, facing.getOffsetZ()).multiply(0.3);
                p.setVelocity(d.x, p.getVelocity().y, d.z);
            }
        });

        reg(new Module("AutoBuild", "World", "Places blocks in the direction you're facing (builds a wall as you walk backward).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                if (!(p.getMainHandStack().getItem() instanceof BlockItem)) {
                    for (int i = 0; i < 9; i++) if (p.getInventory().getStack(i).getItem() instanceof BlockItem) { p.getInventory().selectedSlot = i; break; }
                }
                Direction facing = p.getHorizontalFacing();
                BlockPos target = p.getBlockPos().offset(facing);
                if (!mc.world.getBlockState(target).isReplaceable()) return;
                BlockPos support = target.offset(facing);
                if (mc.world.getBlockState(support).isReplaceable()) return;
                Vec3d hit = Vec3d.ofCenter(support);
                mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(hit, facing.getOpposite(), support, false));
                p.swingHand(Hand.MAIN_HAND);
            }
        });

        reg(new Module("BonemealAura", "World", "Right-clicks nearby crops/saplings with bonemeal from your hotbar.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                int slot = -1;
                for (int i = 0; i < 9; i++) if (p.getInventory().getStack(i).isOf(Items.BONE_MEAL)) { slot = i; break; }
                if (slot < 0) return;
                BlockPos origin = p.getBlockPos();
                int r = (int) value;
                for (int x = -r; x <= r; x++) for (int y = -2; y <= 2; y++) for (int z = -r; z <= r; z++) {
                    BlockPos bp = origin.add(x, y, z);
                    var state = mc.world.getBlockState(bp);
                    if (state.getBlock() instanceof Fertilizable) {
                        int prev = p.getInventory().selectedSlot;
                        p.getInventory().selectedSlot = slot;
                        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND,
                                new BlockHitResult(Vec3d.ofCenter(bp), Direction.UP, bp, false));
                        p.getInventory().selectedSlot = prev;
                        return;
                    }
                }
            }
        }.withValue("Radius", 4, 1, 8, 1));

        reg(new Module("AutoFarm", "World", "Harvests mature crops in range (does not replant).") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                BlockPos origin = p.getBlockPos();
                int r = (int) value;
                for (int x = -r; x <= r; x++) for (int y = -1; y <= 1; y++) for (int z = -r; z <= r; z++) {
                    BlockPos bp = origin.add(x, y, z);
                    var state = mc.world.getBlockState(bp);
                    if (state.getBlock() instanceof CropBlock crop && crop.isMature(state)) {
                        mc.interactionManager.attackBlock(bp, Direction.UP);
                        p.swingHand(Hand.MAIN_HAND);
                        return;
                    }
                }
            }
        }.withValue("Radius", 4, 1, 8, 1));

        reg(new Module("TreeBot", "World", "Breaks log blocks in range automatically.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                BlockPos origin = p.getBlockPos();
                int r = (int) value;
                for (int x = -r; x <= r; x++) for (int y = -1; y <= r * 2; y++) for (int z = -r; z <= r; z++) {
                    BlockPos bp = origin.add(x, y, z);
                    if (mc.world.getBlockState(bp).isIn(net.minecraft.registry.tag.BlockTags.LOGS)) {
                        mc.interactionManager.attackBlock(bp, Direction.UP);
                        p.swingHand(Hand.MAIN_HAND);
                        return;
                    }
                }
            }
        }.withValue("Radius", 4, 1, 8, 1));

        reg(new Module("LiquidInteract", "World", "Lets you place blocks directly onto water/lava source blocks.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null || !mc.options.useKey.isPressed()) return;
                if (!(p.getMainHandStack().getItem() instanceof BlockItem)) return;
                if (mc.crosshairTarget instanceof BlockHitResult bhr) {
                    var state = mc.world.getBlockState(bhr.getBlockPos());
                    if (!state.getFluidState().isEmpty()) {
                        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, bhr);
                        p.swingHand(Hand.MAIN_HAND);
                    }
                }
            }
        });

        reg(new Module("Excavator", "World", "Clears every block in a cuboid centered on you, a few per tick.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (mc.interactionManager == null) return;
                int r = (int) value;
                BlockPos origin = p.getBlockPos();
                int done = 0;
                for (int x = -r; x <= r && done < 3; x++)
                    for (int y = -1; y <= 3 && done < 3; y++)
                        for (int z = -r; z <= r && done < 3; z++) {
                            BlockPos bp = origin.add(x, y, z);
                            var st = mc.world.getBlockState(bp);
                            if (!st.isAir() && st.getHardness(mc.world, bp) >= 0) {
                                mc.interactionManager.attackBlock(bp, Direction.UP);
                                p.swingHand(Hand.MAIN_HAND);
                                done++;
                            }
                        }
            }
        }.withValue("Radius", 3, 1, 6, 1));

        reg(new Module("ChestStealer", "Player", "Quick-moves every item out of an open container into your inventory.") {
            int cooldown;
            @Override public void onTick(MinecraftClient mc) {
                if (!(mc.currentScreen instanceof HandledScreen<?> hs) || mc.interactionManager == null) return;
                if (--cooldown > 0) return;
                ScreenHandler sh = hs.getScreenHandler();
                int containerSlots = sh.slots.size() - mc.player.getInventory().size();
                for (int i = 0; i < containerSlots; i++) {
                    if (!sh.getSlot(i).getStack().isEmpty()) {
                        mc.interactionManager.clickSlot(sh.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
                        cooldown = 2;
                        return;
                    }
                }
            }
        });

        reg(new Module("InvCleaner", "Player", "Drops junk items (dirt, cobblestone, rotten flesh) from your inventory.") {
            int cooldown;
            @Override public void onTick(MinecraftClient mc) {
                if (--cooldown > 0 || mc.interactionManager == null) return;
                ClientPlayerEntity p = mc.player;
                for (int i = 0; i < p.getInventory().size(); i++) {
                    ItemStack st = p.getInventory().getStack(i);
                    if (st.isOf(Items.COBBLESTONE) || st.isOf(Items.DIRT) || st.isOf(Items.ROTTEN_FLESH) || st.isOf(Items.POISONOUS_POTATO)) {
                        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, i < 9 ? i + 36 : i, 1, SlotActionType.THROW, p);
                        cooldown = 5;
                        return;
                    }
                }
            }
        });

        reg(new Module("Parkour", "Movement", "Auto-jumps when it detects a gap ahead while you're moving forward.") {
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!p.isOnGround()) return;
                Vec3d d = inputDir(p);
                if (d == Vec3d.ZERO) return;
                BlockPos ahead = BlockPos.ofFloored(p.getX() + d.x, p.getY(), p.getZ() + d.z);
                if (mc.world.getBlockState(ahead.down()).isAir() && !mc.world.getBlockState(ahead).isAir()) {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x, 0.42, v.z);
                }
            }
        });

        reg(new Module("AutoFish", "Player", "Recasts your fishing rod when it detects a bite (heuristic, may need tuning).") {
            FishingBobberEntity bobber;
            double lastY; int idle;
            @Override public void onTick(MinecraftClient mc) {
                ClientPlayerEntity p = mc.player;
                if (!(p.getMainHandStack().getItem() instanceof FishingRodItem) || mc.interactionManager == null) return;
                if (p.fishHook == null) {
                    if (++idle > 100) { mc.interactionManager.interactItem(p, Hand.MAIN_HAND); idle = 0; }
                    return;
                }
                double dy = p.fishHook.getY() - lastY;
                lastY = p.fishHook.getY();
                if (dy < -0.1) {
                    mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                }
            }
        });
    }
}
