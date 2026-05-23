package net.micmu.mcmods.micwands.core;

import java.util.UUID;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.*;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.passive.IAnimals;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.EnumCreatureAttribute;

public class WandsCore {
    // @formatter:off
    public static final String NBT_KEY_B_PACIFIED             = "Pacified";
    public static final String NBT_KEY_B_PERMANENT_FIRE       = "PermanentFire";
    public static final String NBT_KEY_I_ORIGINAL_AGE         = "OriginalAge";
    public static final String NBT_KEY_S_FOLLOW_PLAYER        = "FollowPlayer";
    public static final String NBT_KEY_S_FOLLOW_LAST_PLAYER   = "FollowLastPlayer";
    public static final String NBT_KEY_L_FOLLOW_LAST_TIME     = "FollowLastTime";
    public static final String NBT_KEY_MiCOWNER               = "MicOwner";
    public static final String NBT_KEY_S_FACTION_DISPLAY      = "MiCFactionDisplay";
    public static final String NBT_KEY_B_SUNBURN_IMMUNE       = "MicSunburnImmune";
    // @formatter:on
    private static final WandsCore INSTANCE = new WandsCore();
    private static final int PARMANENT_BABY_MAX_AGE = -500000000;
    private final WarpBlockManager warpBlockManager = new WarpBlockManager();
    private final MobAIManager mobAIManager = new MobAIManager();

    boolean isSameFaction(EntityLivingBase entity1, EntityLivingBase entity2) {
        return mobAIManager.isSameFaction(entity1, entity2);
    }

    @SubscribeEvent
    public void onEntityDamage(LivingAttackEvent event) {
        Entity source = event.getSource().getTrueSource();
        if (source instanceof EntityLivingBase
                && event.getEntity() instanceof EntityLivingBase
                && source.world != null) {
            FactionManager.getInstance(source.world).onEntityDamage(event);
        }
    }

    public static WandsCore getInstance() {
        return INSTANCE;
    }

    public boolean canSilence(EntityLivingBase entity) {
        return (entity instanceof EntityLiving) && !(entity instanceof EntityDragon) && !(entity instanceof EntityWither);
    }

    public int wandSilence(EntityLivingBase entity) {
        if (!canSilence(entity))
            return -1;
        boolean b = !entity.isSilent();
        entity.setSilent(b);
        return b ? 1 : 0;
    }

    public boolean canAge(EntityLivingBase entity) {
        return (entity instanceof EntityAgeable) && ((EntityAgeable) entity).isChild();
    }

    public int wandAge(EntityLivingBase entity) {
        if (!canAge(entity))
            return -1;
        EntityAgeable mob = (EntityAgeable) entity;
        int age = mob.getGrowingAge();
        if (age > PARMANENT_BABY_MAX_AGE) {
            entity.getEntityData().setInteger(NBT_KEY_I_ORIGINAL_AGE, age);
            mob.setGrowingAge(-2000000000);
            return 1;
        } else {
            age = entity.getEntityData().getInteger(NBT_KEY_I_ORIGINAL_AGE);
            if (age > -2)
                age = -24000;
            mob.setGrowingAge(age);
            return 0;
        }
    }

    public boolean isEnfeebled(EntityLivingBase entity) {
        if ((entity instanceof EntityLiving) && ((EntityLiving) entity).isNoDespawnRequired() && (entity instanceof IMob)) {
            final IAttributeInstance dmg = entity.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
            return ((dmg == null) || (dmg.getBaseValue() == 0.0D)) && (entity.getEntityData().getByte(NBT_KEY_B_PACIFIED) != (byte) 0);
        }
        return false;
    }

    public boolean canEnfeeble(EntityLivingBase entity) {
        return (entity instanceof EntityLiving) && (entity instanceof IMob) && !entity.isDead;
    }

    public int wandEnfeeble(EntityLivingBase entity) {
        return canEnfeeble(entity) ? doEnfebleOrPacify((EntityLiving) entity, false, null) : -1;
    }

    public boolean isPacified(EntityLivingBase entity) {
        if ((entity instanceof EntityLiving) && ((EntityLiving) entity).isNoDespawnRequired() && (entity instanceof IMob)) {
            return (entity.getEntityData().getByte(NBT_KEY_B_PACIFIED) == (byte) 1);
        }
        return false;
    }

    public boolean canPacify(EntityLivingBase entity) {
        return canEnfeeble(entity);
    }

    public int wandPacify(EntityLivingBase entity, EntityPlayer caster) {
        if (entity.world.isRemote)
            return -1;
        return canPacify(entity) ? doEnfebleOrPacify((EntityLiving) entity, true, caster) : -1;
    }

    public boolean isFollowingPlayer(EntityLivingBase entity, EntityPlayer player) {
        if (player != null && canFollowing(entity, player)) {
            String s = entity.getEntityData().getString(NBT_KEY_S_FOLLOW_PLAYER);
            return (s != null) && !s.isEmpty() && s.equals(player.getCachedUniqueIdString())
                    && isSameFaction(entity, player);
        }
        return false;
    }

    public boolean isFollowing(EntityLivingBase entity) {
        return !entity.getEntityData().getString(NBT_KEY_S_FOLLOW_PLAYER).isEmpty();
    }

    public boolean canFollowing(EntityLivingBase entity, EntityPlayer player) {
        if (entity == null || player == null || !(entity instanceof EntityLiving) || entity.isDead) {
            return false;
        }

        if (entity instanceof EntityIronGolem) {
            return ((EntityIronGolem) entity).isPlayerCreated();
        }
        return (entity instanceof EntityVillager)
                || ((entity instanceof IAnimals) && !(entity instanceof IMob))
                || (isPacified(entity));
    }

    public int wandFollowing(EntityLivingBase entity, EntityPlayer player) {
        return canFollowing(entity, player) ? doFollowing((EntityLiving) entity, player, false) : -1;
    }

    public boolean isFire(EntityLivingBase entity) {
        return canFire(entity, null) && entity.getEntityData().getBoolean(NBT_KEY_B_PERMANENT_FIRE);
    }

    public boolean canFire(EntityLivingBase entity, EntityPlayer player) {
        return !entity.isImmuneToFire() && canFollowing(entity, player);
    }

    public int wandFire(EntityLivingBase entity, EntityPlayer player) {
        if (!canFire(entity, player))
            return -1;
        if (entity.getEntityData().getBoolean(NBT_KEY_B_PERMANENT_FIRE)) {
            entity.getEntityData().removeTag(NBT_KEY_B_PERMANENT_FIRE);
            mobAIManager.updateMobAI((EntityLiving) entity, false, -1, 0);
            entity.extinguish();
            entity.removePotionEffect(MobEffects.FIRE_RESISTANCE);
            return 0;
        } else {
            entity.getEntityData().setBoolean(NBT_KEY_B_PERMANENT_FIRE, true);
            mobAIManager.updateMobAI((EntityLiving) entity, false, -1, 1);
            return 1;
        }
    }

    public void initializeMob(EntityLiving mob) {
        if (mob.isDead)
            return;
        boolean p = isPacified(mob);
        boolean f = isFollowing(mob);
        boolean i = isFire(mob);
        if (p || f || i) {
            mobAIManager.updateMobAI(mob, p, (f ? 1 : 0), (i ? 1 : 0));
            if (i)
                applyBurnEffects(mob);
        }
        if (mob instanceof EntityAgeable) {
            int a = ((EntityAgeable) mob).getGrowingAge();
            if ((a <= PARMANENT_BABY_MAX_AGE) && (a > -1900000000))
                ((EntityAgeable) mob).setGrowingAge(-2000000000);
        }
        if (mob instanceof EntityIronGolem)
            mobAIManager.updateGolemAI((EntityIronGolem) mob, 3);
        if (mob instanceof EntitySnowman)
            mobAIManager.updateGolemAI((EntitySnowman) mob, 1);
    }

    public void initializeNewTamedAnimal(EntityAnimal animal, EntityPlayer player) {
        if (isFollowing(animal) && (!(animal instanceof AbstractHorse) || (player == null) || player.getCachedUniqueIdString().equals(animal.getEntityData().getString(NBT_KEY_S_FOLLOW_PLAYER))))
            doFollowing(animal, player, true);
    }

    public boolean warpToPlayerFollowing(EntityLivingBase creature, EntityPlayer player) {
        if (isFollowingPlayer(creature, player)) {
            EntityAITasks tasks = ((EntityLiving) creature).tasks;
            if (tasks != null)
                for (EntityAITasks.EntityAITaskEntry e : tasks.taskEntries)
                    if (e.action.getClass() == AIMobFollowPlayer.class)
                        return ((AIMobFollowPlayer) e.action).warpToPlayer(player);
        }
        return false;
    }

    protected int applyBurnEffects(EntityLiving creature) {
        int tick = 18 + creature.getRNG().nextInt(6);
        creature.addPotionEffect(new PotionEffect(MobEffects.FIRE_RESISTANCE, ((tick + 2) * 20), 0, false, false));
        creature.setFire(tick);
        return tick;
    }

    public boolean isNegateWarpDamage(EntityLiving creature) {
        EntityAITasks tasks = creature.tasks;
        if (tasks == null)
            return false;
        long p = 0L;
        for (EntityAITasks.EntityAITaskEntry e : tasks.taskEntries) {
            if (e.action.getClass() == AIMobFollowPlayer.class) {
                p = ((AIMobFollowPlayer) e.action).getLastWarp();
                break;
            }
        }
        return (creature.world.getTotalWorldTime() < p);
    }

    boolean isAvoidWarpBlock(IBlockState bs) {
        return warpBlockManager.isAvoidWarpBlock(bs);
    }

    private int doEnfebleOrPacify(EntityLiving mob, boolean pacify, EntityPlayer caster) {
        if (!(mob instanceof IMob))
            return -1;
        IAttributeInstance atr = mob.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        double v = 0.0D;
        if (atr != null)
            v = atr.getBaseValue();
        if (pacify) {
            if ((v == 0.0D) && (mob.getEntityData().getByte(NBT_KEY_B_PACIFIED) == (byte) 1))
                return 0;
        } else if (v == 0.0D) {
            if (mob.getEntityData().getByte(NBT_KEY_B_PACIFIED) != (byte) 0)
                return 0;
        }
        mob.enablePersistence();
        if ((atr != null) && (v != 0.0D))
            atr.setBaseValue(0.0D);
        atr = mob.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE);
        if (atr != null) {
            v = atr.getBaseValue();
            if (v > 16.0D)
                atr.setBaseValue(16.0D);
        }
        if (pacify) {
            if (FactionManager.getInstance(mob.world).canAddMoreMembers(caster.getUniqueID().toString())) {
                FactionManager factionManager = FactionManager.getInstance(mob.world);
                factionManager.addTamedMobToPlayerFaction(mob, caster);
                mob.getEntityData().setByte(NBT_KEY_B_PACIFIED, (byte) 1);
                mob.getEntityData().setUniqueId(NBT_KEY_MiCOWNER, caster.getUniqueID());
                if (mob.getCreatureAttribute() == EnumCreatureAttribute.UNDEAD) {
                    FactionManager.getInstance(mob.world).setupUndeadEquipment(mob, caster);
                }
                mobAIManager.updateMobAI(mob, true, -1, -1);
            } else if (FactionManager.getInstance(mob.world).isFactionFull(caster.getUniqueID().toString())) {
                return -2;
            }
        } else if (mob.getEntityData().getByte(NBT_KEY_B_PACIFIED) == (byte) 0) {
            mob.getEntityData().setByte(NBT_KEY_B_PACIFIED, (byte) 2);
            mob.setCanPickUpLoot(false);
            ItemStack stack = mob.getHeldItem(EnumHand.MAIN_HAND);
            if ((stack != null) && !stack.isEmpty()) {
                mob.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
                BlockPos p = mob.getPosition();
                InventoryHelper.spawnItemStack(mob.world, p.getX(), p.getY(), p.getZ(), stack);
            }
        }
        return 1;
    }

    private int doFollowing(EntityLiving mob, EntityPlayer player, boolean forceUnfollow) {
        String s;
        if (forceUnfollow || isFollowing(mob)) {
            s = mob.getEntityData().getString(NBT_KEY_S_FOLLOW_PLAYER);
            if (!forceUnfollow && ((s == null) || (player == null) || !s.equals(player.getCachedUniqueIdString())))
                return -2;
            mob.getEntityData().removeTag(NBT_KEY_S_FOLLOW_PLAYER);
            if (s != null) {
                mob.getEntityData().setString(NBT_KEY_S_FOLLOW_LAST_PLAYER, s);
                mob.getEntityData().setLong(NBT_KEY_L_FOLLOW_LAST_TIME, mob.getEntityWorld().getTotalWorldTime());
            } else {
                mob.getEntityData().removeTag(NBT_KEY_S_FOLLOW_LAST_PLAYER);
                mob.getEntityData().removeTag(NBT_KEY_L_FOLLOW_LAST_TIME);
            }
            mobAIManager.updateMobAI(mob, false, 0, -1);
            return 3;
        } else if (player != null) {
            UUID owner = null;
            boolean tamedNotHorse = false;
            if ((mob instanceof AbstractHorse) && ((AbstractHorse) mob).isTame()) {
                owner = ((AbstractHorse) mob).getOwnerUniqueId();
            } else if ((mob instanceof EntityTameable) && ((EntityTameable) mob).isTamed()) {
                owner = ((EntityTameable) mob).getOwnerId();
                tamedNotHorse = true;
            }
            if ((owner != null && !owner.equals(player.getUniqueID()))
                    || (mob.world != null
                    && FactionManager.getInstance(mob.world) != null
                    && FactionManager.getInstance(mob.world).getEntityFaction(mob.getPersistentID()) != null
                    && !FactionManager.getInstance(mob.world).isSameFaction(mob, player))) {
                return -2;
            }

            if (tamedNotHorse)
                return -3;
            long now = mob.getEntityWorld().getTotalWorldTime();
            long ts = mob.getEntityData().getLong(NBT_KEY_L_FOLLOW_LAST_TIME);
            s = mob.getEntityData().getString(NBT_KEY_S_FOLLOW_LAST_PLAYER);
            if (s != null)
                mob.getEntityData().removeTag(NBT_KEY_S_FOLLOW_LAST_PLAYER);
            mob.getEntityData().setString(NBT_KEY_S_FOLLOW_PLAYER, player.getCachedUniqueIdString());
            mob.getEntityData().setLong(NBT_KEY_L_FOLLOW_LAST_TIME, now);
            mobAIManager.updateMobAI(mob, false, 1, -1);
            if ((s != null) && s.equals(player.getCachedUniqueIdString()))
                return (Math.abs(now - ts) <= 6000L) ? 2 : 4;
            return 1;
        }
        return -3;
    }

    private WandsCore() {
    }

    @SubscribeEvent
    public void onEntityTame(AnimalTameEvent event) {
        EntityLivingBase entity = event.getAnimal();
        EntityPlayer owner = event.getTamer();
        FactionManager.getInstance(entity.world).addTamedEntity(entity, owner.getPersistentID());
    }

    @SubscribeEvent
    public void onLivingSetAttackTarget(LivingSetAttackTargetEvent event) {
        if (event.getEntity() instanceof EntityTameable) {
            EntityTameable tameable = (EntityTameable) event.getEntity();
            if (tameable.isTamed() && event.getTarget() != null) {
                boolean hasFaction = FactionManager.getInstance(event.getEntity().world)
                        .getPlayerFaction(event.getTarget().getPersistentID()) != null;
                if (hasFaction) {
                    tameable.setAttackTarget(null);
                    tameable.targetTasks.taskEntries.removeIf(task ->
                            task.action instanceof EntityAIAttackMelee ||
                                    task.action instanceof EntityAIAttackRanged
                    );
                }
            }
        }
    }
}
