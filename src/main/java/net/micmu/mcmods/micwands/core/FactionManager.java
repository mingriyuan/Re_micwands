package net.micmu.mcmods.micwands.core;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.server.MinecraftServer;


import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 在类声明上方添加事件总线订阅
@net.minecraftforge.fml.common.Mod.EventBusSubscriber
public class FactionManager {
    private static final String DATA_NAME = "MicWandsFactions";
    private static final Map<Integer, FactionManager> INSTANCES = new ConcurrentHashMap<>();
    private final World world;
    private final FactionData data;

    /**
     * 私有构造函数，从世界加载或创建阵营数据
     */
    private FactionManager(World world) {
        this.world = world;
        this.data = (FactionData) world.loadData(FactionData.class, DATA_NAME);
        if (this.data == null) {
            world.setData(DATA_NAME, new FactionData(DATA_NAME));
        }
    }

    /**
     * 获取指定世界的阵营管理器实例（按维度ID缓存）
     */
    public static FactionManager getInstance(World world) {
        if (world == null)
            return null;
        int dimId = world.provider.getDimension();
        FactionManager instance = INSTANCES.get(dimId);
        if (instance == null || instance.world != world) {
            instance = new FactionManager(world);
            INSTANCES.put(dimId, instance);
        }
        return instance;
    }

    /**
     * 创建新阵营，并设置创始人
     */
    public void createFaction(String name, UUID founder) {
        data.factionMembers.put(name, new HashSet<UUID>());
        data.playerFactions.put(founder, name);
        data.markDirty();
    }

    /**
     * 为阵营生物设置带有派系名称的显示名称标签
     */
    private void setupEntityDisplayName(EntityLivingBase entity, String factionName) {
        if (entity instanceof EntityLiving) {
            EntityLiving mob = (EntityLiving) entity;
            String displayName = factionName + I18n.format("micwands.display.retinue");
            mob.setCustomNameTag(displayName);
            mob.setAlwaysRenderNameTag(true);

            NBTTagCompound nbt = mob.getEntityData();
            nbt.setString(WandsCore.NBT_KEY_S_FACTION_DISPLAY, factionName);
            if (!mob.world.isRemote) {
                mob.writeEntityToNBT(nbt);
            }
        }
    }

    /**
     * 将玩家驯服的生物加入其阵营（使用玩家UUID作为阵营标识）
     */
    public void addTamedMobToPlayerFaction(EntityLiving mob, EntityPlayer caster) {
        // 新增实体阵营存在性检查
        if (getPlayerFaction(mob.getUniqueID()) != null) {
            return;
        }
        UUID ownerUUID = caster.getUniqueID();
        String factionUUID = ownerUUID.toString();
        String factionName = caster.getName();

        if (getPlayerFaction(ownerUUID) == null) {
            createFaction(factionUUID, ownerUUID);
            data.playerNames.put(ownerUUID, factionName);
        }
        addEntityToFaction(mob.getUniqueID(), factionUUID);

        // 调用显示名称设置方法
        setupEntityDisplayName(mob, factionName);
    }

    /**
     * 处理实体被驯服时的阵营同步（通过驯服事件触发）
     */
    public void addTamedEntity(EntityLivingBase entity, UUID ownerId) {
        // 新增实体阵营存在性检查
        if (getPlayerFaction(entity.getPersistentID()) != null) {
            return;
        }
        String factionUUID = ownerId.toString();
        String factionName = null;

        if (getPlayerFaction(ownerId) == null) {
            createFaction(factionUUID, ownerId);
            EntityPlayer player = entity.world.getPlayerEntityByUUID(ownerId);
            if (player != null) {
                factionName = player.getName();
                data.playerNames.put(ownerId, factionName);
            }
        } else {
            factionName = data.playerNames.get(ownerId);
        }

        data.playerFactions.put(entity.getPersistentID(), factionUUID);
        data.markDirty();

        // 添加显示名称设置
        if (factionName != null && entity instanceof EntityLiving) {
            setupEntityDisplayName(entity, factionName);
        }
    }

    /**
     * 将指定实体ID加入目标阵营
     */
    public void addEntityToFaction(UUID entityId, String factionName) {
        if (isFactionFull(factionName)) {
            return; // 已达上限则不添加
        }
        
        HashSet<UUID> factionSet = data.factionMembers.get(factionName);
        if (factionSet != null) {
            if (factionSet.add(entityId)) { // 仅在集合变化时标记脏数据
                data.playerFactions.put(entityId, factionName);
                data.markDirty();
            }
        }
    }


    /**
     * 获取玩家所属阵营名称
     */
    public String getPlayerFaction(UUID playerId) {
        return data != null ? data.playerFactions.get(playerId) : null;  // 添加空安全检查
    }

    /**
     * 阵营数据持久化存储类（继承WorldSavedData实现自动读写）
     */
    public static class FactionData extends WorldSavedData {
        public final Map<String, HashSet<UUID>> factionMembers = new HashMap<>();
        public final Map<UUID, String> playerFactions = new HashMap<>();
        public final Map<UUID, String> playerNames = new HashMap<>();
        public final Map<String, NBTTagCompound> homePositions = new HashMap<>();

        /**
         * 阵营数据构造函数
         */
        public FactionData(String name) {
            super(name);
        }

        /**
         * 从NBT中读取所有阵营数据（成员、映射、名称、家园位置）
         */
        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            NBTTagCompound factions = nbt.getCompoundTag("factions");
            for (String key : factions.getKeySet()) {
                NBTTagList members = factions.getTagList(key, 10);
                HashSet<UUID> set = new HashSet<>();
                for (NBTBase entry : members) {
                    set.add(NBTUtil.getUUIDFromTag((NBTTagCompound) entry));
                }
                factionMembers.put(key, set);
            }

            NBTTagCompound playerMap = nbt.getCompoundTag("playerMap");
            for (String uuidStr : playerMap.getKeySet()) {
                playerFactions.put(UUID.fromString(uuidStr), playerMap.getString(uuidStr));
            }

            NBTTagCompound nameMap = nbt.getCompoundTag("playerNames");
            for (String uuidStr : nameMap.getKeySet()) {
                playerNames.put(UUID.fromString(uuidStr), nameMap.getString(uuidStr));
            }

            NBTTagCompound homes = nbt.getCompoundTag("homes");
            for (String key : homes.getKeySet()) {
                homePositions.put(key, homes.getCompoundTag(key));
            }
        }

        /**
         * 将所有阵营数据写入NBT进行持久化存储
         */
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound compound) {
            NBTTagCompound factions = new NBTTagCompound();
            for (Map.Entry<String, HashSet<UUID>> entry : factionMembers.entrySet()) {
                NBTTagList list = new NBTTagList();
                for (UUID id : entry.getValue()) {
                    list.appendTag(NBTUtil.createUUIDTag(id));
                }
                factions.setTag(entry.getKey(), list);
            }

            NBTTagCompound playerMap = new NBTTagCompound();
            for (Map.Entry<UUID, String> entry : playerFactions.entrySet()) {
                playerMap.setString(entry.getKey().toString(), entry.getValue());
            }

            NBTTagCompound nameMap = new NBTTagCompound();
            for (Map.Entry<UUID, String> entry : playerNames.entrySet()) {
                nameMap.setString(entry.getKey().toString(), entry.getValue());
            }

            NBTTagCompound homes = new NBTTagCompound();
            for (Map.Entry<String, NBTTagCompound> entry : homePositions.entrySet()) {
                homes.setTag(entry.getKey(), entry.getValue());
            }

            compound.setTag("factions", factions);
            compound.setTag("playerMap", playerMap);
            compound.setTag("playerNames", nameMap);
            compound.setTag("homes", homes);
            return compound;
        }

        /**
         * 查询实体所属阵营名称
         */
        public String getEntityFaction(UUID entityId) {
            return playerFactions.getOrDefault(entityId, null);
        }
    }
    /**
     * 获取任意实体所属的阵营名称（委托给FactionData）
     */
    public String getEntityFaction(UUID entityId) {
        return data != null ? data.getEntityFaction(entityId) : null;
    }
    /**
     * 检查两个实体是否属于同一阵营
     */
    public boolean isSameFaction(EntityLivingBase entity1, EntityLivingBase entity2) {
        // 基础空指针检查
        if (entity1 == null || entity2 == null || entity1.world == null || entity1.world.isRemote) {
            return false;
        }
    
        // 获取双方阵营
        String faction1 = getPlayerFaction(entity1.getPersistentID());
        String faction2 = getPlayerFaction(entity2.getPersistentID());
    
        // 处理玩家和生物的关系
        return faction1 != null && faction2 != null && faction1.equals(faction2);
    }
    
    /**
     * 处理同阵营伤害取消（PVP伤害不受影响）
     */
    public void onEntityDamage(LivingAttackEvent event) {
        // 标记有防阳光标记的生物免疫火焰/阳光伤害（骷髅不再被阳光烧毁头盔）
        EntityLivingBase victim = event.getEntityLiving();
        if (victim != null && victim.getEntityData().getBoolean(WandsCore.NBT_KEY_B_SUNBURN_IMMUNE)) {
            DamageSource dmgSrc = event.getSource();
            if (dmgSrc == DamageSource.ON_FIRE
                    || dmgSrc == DamageSource.IN_FIRE
                    || dmgSrc == DamageSource.LAVA
                    || dmgSrc == DamageSource.HOT_FLOOR) {
                victim.extinguish();
                event.setCanceled(true);
                return;
            }
        }
        Entity source = event.getSource().getTrueSource();
        if (source instanceof EntityLivingBase
                && event.getEntity() instanceof EntityLivingBase
                && source.world != null) {
            EntityLivingBase attacker = (EntityLivingBase) source;
            EntityLivingBase target = (EntityLivingBase) event.getEntity();
            // PVP 不应被阵营系统取消
            if (attacker instanceof EntityPlayer && target instanceof EntityPlayer)
                return;
            if (isSameFaction(attacker, target)) {
                event.setCanceled(true);
                if (attacker instanceof EntityLiving) {
                    ((EntityLiving) attacker).setAttackTarget(null);
                    ((EntityLiving) attacker).setRevengeTarget(null);
                }
                if (target instanceof EntityLiving) {
                    ((EntityLiving) target).setAttackTarget(null);
                    ((EntityLiving) target).setRevengeTarget(null);
                }
            }
        }
    }
    
    /**
     * 实体死亡时将其从阵营数据中移除，并通知阵营创始人
     */
    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        // 排除玩家实体
        if (entity instanceof EntityPlayer || entity.world.isRemote) 
            return;

        FactionManager fm = FactionManager.getInstance(entity.world);
        if (fm.data == null) return;

        UUID entityId = entity.getPersistentID();
        String faction = fm.getEntityFaction(entityId);
        
        if (faction != null) {
            // 从阵营数据中移除实体
            fm.data.factionMembers.get(faction).remove(entityId);
            fm.data.playerFactions.remove(entityId);
            fm.data.markDirty();
            
            // 获取在线玩家（服务端侧）
            MinecraftServer server = entity.world.getMinecraftServer();
            if (server != null) {
                EntityPlayer founder = server.getPlayerList().getPlayerByUUID(UUID.fromString(faction));
                if (founder != null) {
                    founder.sendMessage(new TextComponentTranslation("msg.micwands.faction.mob_death", entity.getName()));
                    founder.sendStatusMessage(new TextComponentTranslation("msg.micwands.faction.mob_death"), true);
                }
            }
        }
    }

    /**
     * 为加入阵营的亡灵生物装备附魔链甲套装并去除燃烧状态
     */
    public void setupUndeadEquipment(EntityLiving mob, EntityPlayer caster) {
        // 去除燃烧状态
        mob.extinguish();
        // 标记防阳光/火焰伤害，在 onEntityDamage 中拦截
        mob.getEntityData().setBoolean(WandsCore.NBT_KEY_B_SUNBURN_IMMUNE, true);
        
        // 生成装甲掉落物并装备链甲
        for (EntityEquipmentSlot slot : new EntityEquipmentSlot[]{
                EntityEquipmentSlot.HEAD,
                EntityEquipmentSlot.CHEST,
                EntityEquipmentSlot.LEGS,
                EntityEquipmentSlot.FEET
        }) {
            ItemStack oldArmor = mob.getItemStackFromSlot(slot);
            if (!oldArmor.isEmpty()) {
                InventoryHelper.spawnItemStack(mob.world, mob.posX, mob.posY, mob.posZ, oldArmor);
            }
            // 装备链甲逻辑保持不变
            Item chainmailItem = Items.AIR;
            switch (slot) {
                case HEAD: chainmailItem = Items.CHAINMAIL_HELMET; break;
                case CHEST: chainmailItem = Items.CHAINMAIL_CHESTPLATE; break;
                case LEGS: chainmailItem = Items.CHAINMAIL_LEGGINGS; break;
                case FEET: chainmailItem = Items.CHAINMAIL_BOOTS; break;
            }
            // 创建带附魔的链甲
            ItemStack chainmailStack = new ItemStack(chainmailItem);
            chainmailStack.addEnchantment(Enchantments.THORNS, 2);       // 荆棘 II
            chainmailStack.addEnchantment(Enchantments.PROTECTION, 5);   // 保护 V
            mob.setItemStackToSlot(slot, chainmailStack);
        }
    }

    /**
     * 检查是否可以添加新成员
     */
    public boolean canAddMoreMembers(String factionName) {
        return getFactionMemberCount(factionName) < ModConfig.factionIMobMaxMembers;
    }

    /**
     * 获取阵营当前成员数量
     */
    public int getFactionMemberCount(String factionName) {
        if (data == null || factionName == null) 
            return 0;
        HashSet<UUID> members = data.factionMembers.get(factionName);
        return members != null ? members.size() : 0;
    }

    /**
     * 检查是否达到成员上限
     */
    public boolean isFactionFull(String factionName) {
        return getFactionMemberCount(factionName) >= ModConfig.factionIMobMaxMembers;
    }

    /**
     * 设置阵营家园位置（所有成员生物的聚集点）
     */
    public void setFactionHome(UUID ownerId, BlockPos pos) {
        String faction = getPlayerFaction(ownerId);
        if (faction == null || data == null)
            return;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("X", pos.getX());
        tag.setInteger("Y", pos.getY());
        tag.setInteger("Z", pos.getZ());
        data.homePositions.put(faction, tag);
        data.markDirty();
    }

    /**
     * 获取实体所属阵营的家园坐标
     */
    public BlockPos getHomeForEntity(UUID entityId) {
        if (data == null)
            return null;
        String faction = data.getEntityFaction(entityId);
        if (faction == null)
            return null;
        NBTTagCompound tag = data.homePositions.get(faction);
        if (tag == null)
            return null;
        return new BlockPos(tag.getInteger("X"), tag.getInteger("Y"), tag.getInteger("Z"));
    }
}