/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.commands;

import java.util.List;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.scripting.engine.ClassicValues;
import org.orecruncher.lib.scripting.engine.ScriptDialect;
import org.orecruncher.lib.scripting.engine.ScriptEngine;
import org.orecruncher.lib.scripting.engine.ScriptException;
import com.google.common.collect.ImmutableList;

import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nonnull;

@SideOnly(Side.CLIENT)
public class CommandCalc extends ClientCommandBase {

	private final static String COMMAND = ModOptions.commands.calc.commandNameCalc;
	private final static String COMMAND_OPTION_HELP = "help";
	private final static String COMMAND_OPTION_FUNCS = "funcs";
	private final static String COMMAND_OPTION_VARS = "vars";
	private final static String COMMAND_OPTION_OPS = "ops";

	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> ALIAS = ImmutableList.<String>builder()
			.add(ModOptions.commands.calc.commandAliasCalc.split(" ")).build();

	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> HELP = ImmutableList.<String>builder()
			.add(TextFormatting.GOLD + "Calculator command help:")
			.add(TextFormatting.YELLOW + "/" + COMMAND + " <expression>")
			.add(TextFormatting.YELLOW + "/" + COMMAND + " funcs").add(TextFormatting.YELLOW + "/" + COMMAND + " vars")
			.add(TextFormatting.YELLOW + "/" + COMMAND + " ops").build();

	// The classic dialect's operators, by precedence, weakest first
	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> OPERATORS = ImmutableList.of("?: (condition ? then : else)", "||", "&&",
			"== = != <>", "< <= > >=", "+ - ! (not)", "* / %", "- (negation)");

	// The script engine conditions run on, with no game names: its functions and constants
	private static final ScriptEngine ENGINE = new ScriptEngine(ScriptDialect.CLASSIC);

	@Nonnull
	@Override
	public String getName() {
		return COMMAND;
	}

	@Nonnull
	@Override
	public List<String> getAliases() {
		return ALIAS;
	}

	@Nonnull
	@Override
	public String getUsage(@Nonnull final ICommandSender sender) {
		return TextFormatting.GOLD + "/" + COMMAND + " help" + TextFormatting.BLUE + " -- Help for Calculator";
	}

	@Override
	public void execute(@Nonnull final MinecraftServer server, @Nonnull final ICommandSender sender, @Nonnull final String[] parms) {
		try {
			boolean showHelp = false;

			if (parms.length == 0) {
				showHelp = true;
			} else if (COMMAND_OPTION_HELP.compareToIgnoreCase(parms[0]) == 0) {
				showHelp = true;
			} else if (COMMAND_OPTION_FUNCS.compareToIgnoreCase(parms[0]) == 0
					|| COMMAND_OPTION_VARS.compareToIgnoreCase(parms[0]) == 0) {
				// The engine lists its functions and constants together
				sender.sendMessage(new TextComponentString(String.join(", ", ENGINE.names())));
				sender.sendMessage(new TextComponentString("TRUE, FALSE"));
			} else if (COMMAND_OPTION_OPS.compareToIgnoreCase(parms[0]) == 0) {
				for (final String line : OPERATORS)
					sender.sendMessage(new TextComponentString(line));
			} else {
				try {
					final Object result = ENGINE.compile(buildString(parms, 0)).eval();
					sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "-> " + ClassicValues.asString(result)));
				} catch (final ScriptException t) {
					sender.sendMessage(new TextComponentString(TextFormatting.RED + t.getMessage()));
				} catch (final Throwable t) {
					sender.sendMessage(new TextComponentString(TextFormatting.RED + "Internal error"));
					showHelp = true;
				}
			}

			if (showHelp) {
				for (final String line : HELP)
					sender.sendMessage(new TextComponentString(line));
			}

		} catch (final Exception ex) {
			ModBase.log().error("/calc failed", ex);
		}
	}

}
