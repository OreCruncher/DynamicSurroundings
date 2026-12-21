// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * How long what a long-lived collection holds lives, said where it is declared: every static collection field, and
 * every collection field of an effect handler (one for the game), has one or the build fails
 * ({@code LifetimeAnnotationTests}). The question a leak comes from is then answered as the field is written, not
 * left for a review to find (see {@link Lifetimes}, and AGENTS.md's Lifetimes).
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.FIELD)
public @interface Lifetime {

	Scope value();

	/**
	 * What lets it go, or what keeps it from growing: required for {@link Scope#BOUNDED} and {@link Scope#WORLD} /
	 * {@link Scope#SESSION} fields not made with {@link Lifetimes} (which let go themselves)
	 */
	String note() default "";

	enum Scope {
		/**
		 * Filled as the game starts or the configs load (and filled again on a reload): what it holds doesn't grow as
		 * the game is played
		 */
		GAME,
		/**
		 * Let go as the player's world ends (a dimension change, leaving)
		 */
		WORLD,
		/**
		 * Let go as the connection ends
		 */
		SESSION,
		/**
		 * Grows as the game is played, but held to a cap, or by weak references, or emptied as it is used (a queue
		 * drained each tick): the note says how
		 */
		BOUNDED
	}
}
