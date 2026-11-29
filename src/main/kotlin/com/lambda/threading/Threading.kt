package com.lambda.threading

import com.lambda.Lambda
import com.lambda.config.automation.AutomationConfig
import com.lambda.context.Automated
import com.lambda.context.AutomatedSafeContext
import com.lambda.context.SafeContext
import kotlin.concurrent.thread

inline fun runSafe(block: SafeContext.() -> Unit) {
	SafeContext.create()?.block()
}

inline fun runSafeAutomated(block: AutomatedSafeContext.() -> Unit) {
	val context = SafeContext.create() ?: return
	AutomatedSafeContext(context, AutomationConfig.DEFAULT).block()
}

/**
 * Runs [block] in an automated context built from THIS receiver's config
 * (e.g. a PathingRequest), not the global default.
 */
inline fun <R> Automated.runSafeAutomated(block: AutomatedSafeContext.() -> R): R? {
	return AutomatedSafeContext(SafeContext.create() ?: return null, this).run(block)
}

inline fun runSafeGameScheduled(crossinline block: SafeContext.() -> Unit) {
	val mc = Lambda.mc
	mc.execute {
		SafeContext.create()?.block()
	}
}

fun runIO(block: () -> Unit) {
	thread(isDaemon = true, name = "NeoPathfinder-IO") { block() }
}
