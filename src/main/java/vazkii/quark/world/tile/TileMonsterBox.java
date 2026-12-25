package vazkii.quark.world.tile;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import vazkii.arl.block.tile.TileMod;
import vazkii.quark.base.Quark;
import vazkii.quark.base.sounds.QuarkSounds;
import vazkii.quark.world.feature.MonsterBoxes;

import java.util.HashMap;
import java.util.Map;

public class TileMonsterBox extends TileMod implements ITickable {
	private int breakProgress;

	@Override
	public void update() {
		if (world.getDifficulty() == EnumDifficulty.PEACEFUL)
			return;

		BlockPos pos = getPos();

		if (world.isRemote) {
			int x = pos.getX();
			int y = pos.getY();
			int z = pos.getZ();
			world.spawnParticle(breakProgress == 0 ? EnumParticleTypes.FLAME : EnumParticleTypes.SMOKE_LARGE, x + Math.random(), y + Math.random(), z + Math.random(), 0, 0, 0);
		}

		boolean doBreak = breakProgress > 0;
		if (!doBreak)
			doBreak = isPlayerInRange(pos);

		if (doBreak) {
			if (breakProgress == 0)
				world.playSound(null, pos, QuarkSounds.BLOCK_MONSTER_BOX_GROWL, SoundCategory.BLOCKS, 1F, 1F);

			breakProgress++;
			if (breakProgress > MonsterBoxes.activationTime) {
				world.playEvent(2001, pos, Block.getStateId(world.getBlockState(pos)));
				world.setBlockToAir(pos);
				spawnMobs();
			}
		}
	}

	private boolean isPlayerInRange(BlockPos pos) {
		AxisAlignedBB area = new AxisAlignedBB(pos).grow(MonsterBoxes.activationRadius);
		for (EntityPlayer player : world.playerEntities)
			if (!player.isSpectator() && !player.isCreative() && player.getEntityBoundingBox().intersects(area))
				return true;
		return false;
	}

	private void spawnMobs() {
		if (world.isRemote)
			return;

		BlockPos pos = getPos();

		float r = world.rand.nextFloat();
		double min = 0.0;
		Pool pool = null;
		for (int i = 0; i < MonsterBoxes.pools.length; i++) {
			Pool currentPool = new Pool(MonsterBoxes.pools[i]);

			double max = min + currentPool.chance;
			if (r < max) {
				pool = currentPool;
				break;
			}
			min = max;
		}

		if (pool == null) // chances add up to less than 1
			return;

		int mobCount = pool.minCount + world.rand.nextInt(Math.max(pool.maxCount - pool.minCount + 1, 1));
		for (int i = 0; i < mobCount; i++) {
			Entity e = null;

			float r_ = world.rand.nextFloat();
			double min_ = 0.0;
			for (Map.Entry<EntityEntry, Double> entry : pool.entities.entrySet()) {
				EntityEntry entity = entry.getKey();
				Double chance = entry.getValue();

				double max = min_ + chance;
				if (r_ < max) {
					e = entity.newInstance(world);
					break;
				}
				min_ = max;
			}

			if (e == null)
				continue;

			double motionMultiplier = 0.4;
			e.setPosition(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			e.motionX = (world.rand.nextFloat() - 0.5) * motionMultiplier;
			e.motionY = (world.rand.nextFloat() - 0.5) * motionMultiplier;
			e.motionZ = (world.rand.nextFloat() - 0.5) * motionMultiplier;

			world.spawnEntity(e);
		}
	}

	private static class Pool {
		public double chance;
		public int minCount, maxCount;
		public Map<EntityEntry, Double> entities = new HashMap<>();

		public Pool(String source) {
			int start = 0;

			for (int i = start; i < source.length(); i++) {
				if (source.charAt(i) == ' ') {
					chance = Double.parseDouble(source.substring(start, i));
					start = i + 1;
					break;
				}
			}

			for (int i = start; i < source.length(); i++) {
				if (source.charAt(i) == '-') {
					minCount = Integer.parseInt(source.substring(start, i));
					start = i + 1;
					break;
				}
			}

			for (int i = start; i < source.length(); i++) {
				if (source.charAt(i) == ':') {
					maxCount = Integer.parseInt(source.substring(start, i));
					start = i + 2;
					break;
				}
			}

			while (start < source.length()) {
				double mobChance = 0;
				String mobId = null;

				for (int i = start; i < source.length(); i++) {
					if (source.charAt(i) == ' ') {
						mobChance = Double.parseDouble(source.substring(start, i));
						start = i + 1;
						break;
					}
				}

				for (int i = start; i < source.length(); i++) {
					if (source.charAt(i) == ';') {
						mobId = source.substring(start, i);
						start = i + 2;
						break;
					}
				}

				if (mobId == null) { // missing the trailing semicolon
					mobId = source.substring(start);
					start = source.length();
				}

				EntityEntry entity = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(mobId.trim()));
				if (entity == null)
					Quark.LOG.warn("Unknown entity '{}' in monster box pool '{}'", mobId, source);
				else
					entities.put(entity, mobChance);
			}
		}
	}
}
