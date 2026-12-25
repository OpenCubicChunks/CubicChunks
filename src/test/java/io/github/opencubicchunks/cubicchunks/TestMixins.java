/*
 *  This file is part of Cubic Chunks Mod, licensed under the MIT License (MIT).
 *
 *  Copyright (c) 2015-2021 OpenCubicChunks
 *  Copyright (c) 2015-2021 contributors
 *
 *  Permission is hereby granted, free of charge, to any person obtaining a copy
 *  of this software and associated documentation files (the "Software"), to deal
 *  in the Software without restriction, including without limitation the rights
 *  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 *  copies of the Software, and to permit persons to whom the Software is
 *  furnished to do so, subject to the following conditions:
 *
 *  The above copyright notice and this permission notice shall be included in
 *  all copies or substantial portions of the Software.
 *
 *  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 *  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 *  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 *  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 *  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 *  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 *  THE SOFTWARE.
 */
package io.github.opencubicchunks.cubicchunks;

import io.github.opencubicchunks.cubicchunks.tweaker.MixinLogCapture;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.launchwrapper.Launch;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.lwts.runner.LaunchWrapperTestRunner;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.ParametersAreNonnullByDefault;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Applies all Cubic Chunks Mixin configurations and verifies that every Mixin
 * was applied successfully.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@RunWith(LaunchWrapperTestRunner.class)
public class TestMixins {

    private static final List<String> EXPECTED_CONFIGS = Arrays.asList(
            "cubicchunks.mixins.core.json",
            "cubicchunks.mixins.core_sided.vanilla.json",
            "cubicchunks.mixins.fixes.json",
            "cubicchunks.mixins.selectable.json",
            "cubicchunks.mixins.noncritical.json"
    );

    @Test
    public void testAllMixinsApply() throws Exception {
        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        assertNotNull("Mixin environment was not initialised", environment);
        assertNotNull("Mixin transformer was not registered", environment.getActiveTransformer());

        Map<String, Object> configs = getPreparedConfigs(environment);
        List<String> failures = new ArrayList<String>();

        for (String expected : EXPECTED_CONFIGS) {
            if (!configs.containsKey(expected)) {
                failures.add("Mixin configuration was not loaded: " + expected);
            }
        }

        for (Map.Entry<String, Object> entry : configs.entrySet()) {
            Object config = entry.getValue();
            int mixinCount = (Integer) invoke(config, "getMixinCount");
            if (mixinCount <= 0) {
                failures.add(entry.getKey() + " has no prepared mixins");
            }
        }

        // Force-load every target class so that Mixin transforms it. Classes
        // are loaded without initialisation because some Minecraft classes
        // cannot run their static initialisers outside of a bootstrapped game
        // environment. Mixin application happens during class loading,
        // before class initialisation.
        Set<String> targets = new LinkedHashSet<String>();
        for (Object config : configs.values()) {
            targets.addAll(castSet(invoke(config, "getUnhandledTargets")));
        }
        for (String target : targets) {
            try {
                Class.forName(target, false, Launch.classLoader);
            } catch (Throwable t) {
                failures.add("Failed to apply mixins to " + target + ": " + t);
            }
        }

        for (Map.Entry<String, Object> entry : configs.entrySet()) {
            Set<?> unhandledTargets = castSet(invoke(entry.getValue(), "getUnhandledTargets"));
            if (!unhandledTargets.isEmpty()) {
                failures.add(entry.getKey() + " has unhandled targets: " + unhandledTargets);
            }
        }

        failures.addAll(MixinLogCapture.getErrors());
        assertTrue("Mixin application failed:\n" + join(failures), failures.isEmpty());
    }

    private static Map<String, Object> getPreparedConfigs(MixinEnvironment environment) throws Exception {
        Object transformer = environment.getActiveTransformer();
        Object processor = getField(transformer, "processor");
        Collection<?> configList = (Collection<?>) getField(processor, "configs");

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        for (Object config : configList) {
            result.put((String) invoke(config, "getName"), config);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> castSet(Object value) {
        return (Set<String>) value;
    }

    private static Object getField(Object target, String name) throws Exception {
        Field field = null;
        Class<?> type = target.getClass();
        while (type != null && field == null) {
            try {
                field = type.getDeclaredField(name);
            } catch (NoSuchFieldException ex) {
                type = type.getSuperclass();
            }
        }
        assertTrue("Field " + name + " not found in " + target.getClass(), field != null);
        field.setAccessible(true);
        return field.get(target);
    }

    private static Object invoke(Object target, String name) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private static String join(List<String> lines) {
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            builder.append("- ").append(line).append('\n');
        }
        return builder.toString();
    }
}
