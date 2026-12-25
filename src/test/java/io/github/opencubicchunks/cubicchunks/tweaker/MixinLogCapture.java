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
package io.github.opencubicchunks.cubicchunks.tweaker;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Captures error-level log messages emitted by Mixin while the test environment
 * is initialised and while the audit is running. Some Mixin failures (for
 * example during Mixin preparation or target loading) are only logged and do
 * not throw an exception, so tests need to inspect these logs.
 */
public final class MixinLogCapture extends AbstractAppender {

    private static final String APPENDER_NAME = "CubicChunksMixinTestLogCapture";
    private static final List<String> ERRORS = Collections.synchronizedList(new ArrayList<String>());

    private MixinLogCapture() {
        super(APPENDER_NAME, null, null, true, Property.EMPTY_ARRAY);
    }

    public static synchronized void install() {
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        Configuration configuration = context.getConfiguration();
        if (configuration.getAppender(APPENDER_NAME) == null) {
            MixinLogCapture appender = new MixinLogCapture();
            appender.start();
            configuration.addAppender(appender);
            configuration.getRootLogger().addAppender(appender, Level.ERROR, null);
            context.updateLoggers();
        }
    }

    public static List<String> getErrors() {
        synchronized (ERRORS) {
            return new ArrayList<String>(ERRORS);
        }
    }

    public static void clear() {
        ERRORS.clear();
    }

    @Override
    public void append(LogEvent event) {
        if (!event.getLevel().isMoreSpecificThan(Level.ERROR)) {
            return;
        }
        String loggerName = event.getLoggerName();
        if (!isMixinLogger(loggerName)) {
            return;
        }
        String formattedMessage = event.getMessage().getFormattedMessage();
        Throwable thrown = event.getThrown();
        String message = loggerName + ": " + formattedMessage;
        if (thrown != null) {
            message += " [" + thrown.getClass().getName() + ": " + thrown.getMessage() + "]";
        }
        ERRORS.add(message);
    }

    private static boolean isMixinLogger(String loggerName) {
        return "mixin".equals(loggerName)
                || loggerName.startsWith("mixin/")
                || "CubicChunksMixinConfig".equals(loggerName);
    }
}
