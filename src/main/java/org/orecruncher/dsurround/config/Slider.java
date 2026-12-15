// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A number option the config screen shows as a slider over its range (its {@code @RangeInt} or {@code @RangeFloat}),
 * as the 26.x line's {@code @Slider} options are; without it, a text field. Only for options with both ends of a
 * range, narrow enough to drag to a value. Read by the config screen only ({@code client/gui/ConfigSliderEntry}).
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Slider {

	/**
	 * Decimal places a fractional option's slider shows and saves; 0 for a whole number option
	 */
	int decimals() default 0;
}
