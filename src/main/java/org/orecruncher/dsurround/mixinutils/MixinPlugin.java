// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixinutils;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The mod's mixin config plugin ({@code mixins.dsurround.json}): changes nothing, and hands each class a mixin was
 * applied to to {@link OptionalHook}, which looks later at whether the optional hooks applied. Only Mixin's own API,
 * as every provider has it (0.8). Loaded by Mixin alone: nothing else names this class.
 */
public final class MixinPlugin implements IMixinConfigPlugin {

	@Override
	public void onLoad(final String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName,
			final IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName,
			final IMixinInfo mixinInfo) {
		try {
			OptionalHook.record(mixinClassName, targetClass);
		} catch (final VirtualMachineError fatal) {
			throw fatal;
		} catch (final Throwable t) {
			// Never let the check stop a class loading: its hooks are then unknown
		}
	}
}
