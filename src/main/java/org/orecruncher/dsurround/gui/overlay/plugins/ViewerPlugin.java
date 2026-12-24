// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/plugins/ViewerPlugin.java @ c5c3773e2e

package org.orecruncher.dsurround.gui.overlay.plugins;

import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;
import org.orecruncher.dsurround.capabilities.CapabilityEntityData;
import org.orecruncher.dsurround.capabilities.entitydata.IEntityData;
import org.orecruncher.dsurround.client.fx.BlockEffect;
import org.orecruncher.dsurround.client.handlers.EffectManager;
import org.orecruncher.dsurround.client.handlers.FxHandler;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.client.weather.RainSurface;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Section;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.blockstate.BlockStateData;
import org.orecruncher.dsurround.registry.blockstate.BlockStateMatcher;
import org.orecruncher.dsurround.registry.blockstate.BlockStateUtil;
import org.orecruncher.lib.ItemStackUtil;
import org.orecruncher.lib.MCHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * What the player holds and looks at: the item, the block (within 20 blocks), the fluid in front of it, and the
 * entity under the crosshair, with what the mod makes of each (its acoustics, effects, sounds, block tags, the ore
 * dictionary's names). It took the place of the inspection panel shown holding a carrot on a stick.
 */
public final class ViewerPlugin implements IDiagnosticPlugin {

    private static final double RANGE = 20D;
    // Headings within a section, and the class behind something, for the curious
    private static final int HEADING_COLOR = ColorPalette.ORCHID;
    private static final int CLASS_COLOR = ColorPalette.GRAY;
    private static final int ENTRY_COLOR = ColorPalette.GOLD;

    private static List<String> gatherOreNames(final ItemStack stack) {
        final List<String> result = new ArrayList<>();
        if (ItemStackUtil.isValidItemStack(stack))
            for (final int i : OreDictionary.getOreIDs(stack))
                result.add(OreDictionary.getOreName(i));
        return result;
    }

    private static void heading(CollectDiagnosticsEvent event, Section section, String text, List<String> entries) {
        if (entries.isEmpty())
            return;
        event.add(section, text, HEADING_COLOR);
        for (var entry : entries)
            event.add(section, entry, ENTRY_COLOR);
    }

    private void processHeldItem(ItemStack stack, CollectDiagnosticsEvent event) {
        event.add(Section.HeldItem, stack.getDisplayName());
        final String itemName = ItemStackUtil.getItemName(stack);
        if (itemName != null)
            event.add(Section.HeldItem, itemName);
        event.add(Section.HeldItem, stack.getItem().getClass().getName(), CLASS_COLOR);
        heading(event, Section.HeldItem, "Dictionary Names", gatherOreNames(stack));
    }

    private void processBlockHitResult(World world, Entity viewer, RayTraceResult result, Section section, CollectDiagnosticsEvent event) {
        final BlockPos pos = result.getBlockPos();
        final IBlockState state = world.getBlockState(pos);

        final BlockStateMatcher info = BlockStateMatcher.create(state);
        event.add(section, info.toString());
        event.add(section, state.getBlock().getClass().getName(), CLASS_COLOR);
        event.add(section, "Material: " + MCHelper.getMaterialName(state.getMaterial()));
        final SoundType st = state.getBlock().getSoundType(state, world, pos, viewer);
        event.add(section, "Step Sound: " + st.getStepSound().getSoundName());
        event.add(section, "Rain Surface: " + RainSurface.describe(world, pos));
        if (RegistryManager.FOOTSTEPS.hasFootprint(state))
            event.add(section, "Footprints Generated");

        final NBTTagCompound nbt = new NBTTagCompound();
        NBTUtil.writeBlockState(nbt, state);
        event.add(section, nbt.toString());

        final List<String> acoustics = new ArrayList<>();
        RegistryManager.FOOTSTEPS.getBlockMap().collectData(state, acoustics);
        heading(event, section, "Footstep Acoustics", acoustics);

        final BlockStateData data = BlockStateUtil.getStateData(state);
        heading(event, section, "Block Effects", effectNames(data.getEffects()));
        heading(event, section, "Always On Effects", effectNames(data.getAlwaysOnEffects()));
        heading(event, section, "Tags", RegistryManager.TAGS.tagsOf(state));

        final SoundEffect[] sounds = data.getSounds();
        if (sounds.length > 0) {
            final List<String> lines = new ArrayList<>();
            lines.add("Chance: 1 in " + data.getChance());
            for (final SoundEffect s : sounds)
                lines.add(s.toString());
            heading(event, section, "Block Sounds", lines);
        }

        final ItemStack stack = state.getBlock().getPickBlock(state, result, world, pos, Minecraft.getMinecraft().player);
        heading(event, section, "Dictionary Names", gatherOreNames(stack));
    }

    private static List<String> effectNames(BlockEffect[] effects) {
        final List<String> names = new ArrayList<>();
        for (final BlockEffect e : effects)
            names.add(e.getEffectType().getName());
        return names;
    }

    private void processEntityHitResult(Entity entity, CollectDiagnosticsEvent event) {
        final ResourceLocation key = EntityList.getKey(entity);
        event.add(Section.EntityView, entity.getName());
        event.add(Section.EntityView, key != null ? key.toString() : "No ID Found");
        event.add(Section.EntityView, entity.getClass().getName(), CLASS_COLOR);
        heading(event, Section.EntityView, "Entity Tags", new ArrayList<>(entity.getTags()));
        // The mod's entity tags (tags/entity_type), apart from the game's scoreboard tags above
        heading(event, Section.EntityView, "DS Tags", RegistryManager.TAGS.tagsOf(entity.getClass()));

        final IEntityData data = CapabilityEntityData.getCapability(entity);
        if (data != null)
            event.add(Section.EntityView, data.serializeNBT().toString());

        if (entity instanceof EntityLivingBase) {
            final FxHandler fx = EffectManager.instance().lookupService(FxHandler.class);
            final List<String> effects = fx != null ? fx.getEffects(entity) : new ArrayList<>();
            heading(event, Section.EntityView, "Effects", effects.isEmpty() ? listOf("Default Effects") : effects);
        } else {
            event.add(Section.EntityView, "Not a living entity");
        }
    }

    private static List<String> listOf(String line) {
        final List<String> list = new ArrayList<>();
        list.add(line);
        return list;
    }

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity entity = mc.getRenderViewEntity();
        if (entity == null || mc.world == null)
            return;

        try {
            if (entity instanceof EntityLivingBase) {
                final ItemStack stack = ((EntityLivingBase) entity).getHeldItem(EnumHand.MAIN_HAND);
                if (!stack.isEmpty())
                    this.processHeldItem(stack, event);
            }

            final Vec3d eyes = entity.getPositionEyes(1F);
            final Vec3d look = entity.getLook(1F);
            final Vec3d end = eyes.add(look.scale(RANGE));
            final RayTraceResult blockHit = mc.world.rayTraceBlocks(eyes, end, false, false, false);
            final RayTraceResult fluidHit = mc.world.rayTraceBlocks(eyes, end, true, false, false);

            if (blockHit != null && blockHit.typeOfHit == RayTraceResult.Type.BLOCK)
                this.processBlockHitResult(mc.world, entity, blockHit, Section.BlockView, event);

            if (fluidHit != null && fluidHit.typeOfHit == RayTraceResult.Type.BLOCK
                    && (blockHit == null || !fluidHit.getBlockPos().equals(blockHit.getBlockPos())))
                this.processBlockHitResult(mc.world, entity, fluidHit, Section.FluidView, event);

            if (mc.pointedEntity != null)
                this.processEntityHitResult(mc.pointedEntity, event);
        } catch (final Exception ex) {
            // A mod's item, block or entity that can't answer what is asked of it
            event.add(Section.Misc, "Viewer: " + ex, ColorPalette.RED);
        }
    }
}
