package net.micmu.mcmods.micwands.items;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import net.micmu.mcmods.micwands.core.FactionManager;
import net.micmu.mcmods.micwands.core.WandsCore;

/**
 *
 * @author Micmu
 */
public class ItemWandFollow extends ItemWand {

    /**
     *
     * @param name
     */
    public ItemWandFollow(String name) {
        super(name);
    }

    /**
     *
     */
    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (player.isSneaking() && !worldIn.isRemote) {
            IBlockState state = worldIn.getBlockState(pos);
            if (state.isFullBlock() && state.getMaterial() != Material.WATER && state.getMaterial() != Material.LAVA) {
                FactionManager fm = FactionManager.getInstance(worldIn);
                if (fm != null && fm.getPlayerFaction(player.getUniqueID()) != null) {
                    fm.setFactionHome(player.getUniqueID(), pos);
                    player.sendStatusMessage(new TextComponentTranslation("msg.micwands.home.set", pos.getX(), pos.getY(), pos.getZ()), true);
                    return EnumActionResult.SUCCESS;
                }
                return EnumActionResult.PASS;
            }
        }
        return EnumActionResult.PASS;
    }

    @Override
    protected int onWandInteract(EntityPlayer player, EntityLivingBase entity) {
        final WandsCore wc = WandsCore.getInstance();
        if (wc.canFollowing(entity,player)) {  // 添加player参数
            int r = wc.wandFollowing(entity, player);
            if (r >= 0) {
                int cost = 0;
                if (r >= 2) {
                    if (r == 4) {
                        r = 1;
                        cost = 1;
                    } else {
                        r = (r == 2) ? 1 : 0;
                        cost = 10000;
                    }
                }
                player.sendStatusMessage(new TextComponentTranslation("msg.micwands.follow." + r, entity.getName()), true);
                int d = (cost != 0) ? cost : (4 + player.getRNG().nextInt(4));
                return (r == 0) ? -d : d;
            } else if (r == -2) {
                player.sendStatusMessage(new TextComponentTranslation("msg.micwands.err.notowner"), true);
                return 0;
            } else if (r == -3) {
                player.sendStatusMessage(new TextComponentTranslation("msg.micwands.err.tamed"), true);
                return 0;
            }
        }
        player.sendStatusMessage(new TextComponentTranslation("msg.micwands.err.worksonly", new TextComponentTranslation("msg.micwands.err.neutral")), true);
        return 0;
    }

    /**
     *
     */
    @Override
    protected SoundEvent getSoundSuccess(boolean toggleOn) {
        return toggleOn ? SoundEvents.BLOCK_NOTE_BELL : SoundEvents.BLOCK_NOTE_BASS;
    }

    /**
     *
     */
    @Override
    protected float getSoundSuccessPitch(boolean toggleOn) {
        return 1.0f;
    }

    /**
     *
     */
    @Override
    protected int getAnimationDuration(boolean toggleOff) {
        return 20;
    }
}